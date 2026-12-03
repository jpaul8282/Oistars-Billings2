import crypto from 'node:crypto';
import { Currency, Prisma, PrismaClient } from '@prisma/client';
import type Stripe from 'stripe';
import { z } from 'zod';
import { writeAuditLog } from './audit';
import { getOrCreateSystemClearingAccount, postDoubleEntryInTx } from './ledger';
import { parseMinorUnits } from './money';
import { prisma } from './prisma';

const checkoutMetadataSchema = z.object({
  userId: z.string().min(1),
  accountId: z.string().min(1),
  currency: z.enum(['EUR', 'USD', 'GBP']),
  amountMinor: z.string().regex(/^\d+$/),
  topupIdempotencyKey: z.string().min(8),
  paymentMethodLabel: z.string().max(40).optional(),
});

export interface WebhookProcessResult {
  processed: boolean;
  duplicateEvent?: boolean;
  alreadyCredited?: boolean;
  reason?: string;
  transactionId?: string;
}

/**
 * Verifies metadata integrity, guarantees idempotency via StripeWebhookEvent + LedgerTransaction unique keys,
 * and atomically credits the target BankAccount via balanced double-entry bookkeeping.
 */
export async function processVerifiedStripeEvent(
  event: Stripe.Event,
  db: PrismaClient = prisma,
  rawPayload?: string,
): Promise<WebhookProcessResult> {
  if (event.livemode) {
    throw new Error('Live-mode Stripe events are rejected by this test-mode demo.');
  }

  const payloadHash = crypto
    .createHash('sha256')
    .update(rawPayload ?? JSON.stringify(event), 'utf8')
    .digest('hex');

  try {
    return await db.$transaction(async (tx) => {
      // Step 1: Store event ID first — unique PK guarantees exactly-once webhook processing.
      await tx.stripeWebhookEvent.create({
        data: {
          id: event.id,
          type: event.type,
          payloadHash,
        },
      });

      if (
        event.type !== 'checkout.session.completed' &&
        event.type !== 'checkout.session.async_payment_succeeded' &&
        event.type !== 'checkout.session.async_payment_failed'
      ) {
        return { processed: true, reason: `Ignored unhandled event type ${event.type}` };
      }

      const session = event.data.object as Stripe.Checkout.Session;

      if (event.type === 'checkout.session.async_payment_failed') {
        const meta = checkoutMetadataSchema.safeParse(session.metadata);
        if (meta.success) {
          await writeAuditLog(
            {
              actorUserId: meta.data.userId,
              targetUserId: meta.data.userId,
              action: 'STRIPE_TOPUP_ASYNC_FAILED',
              entityType: 'BankAccount',
              entityId: meta.data.accountId,
              metadata: {
                stripeEventId: event.id,
                stripeSessionId: session.id,
              },
            },
            tx,
          );
        }
        return { processed: true, reason: 'Recorded failed async payment.' };
      }

      // Synchronous Checkout methods (card, iDEAL) report payment_status === 'paid' immediately on completed.
      // Async methods (SEPA Direct Debit) report 'unpaid' on completed and settle later via async_payment_succeeded.
      if (event.type === 'checkout.session.completed' && session.payment_status !== 'paid') {
        const meta = checkoutMetadataSchema.safeParse(session.metadata);
        if (meta.success) {
          await writeAuditLog(
            {
              actorUserId: meta.data.userId,
              targetUserId: meta.data.userId,
              action: 'STRIPE_TOPUP_PENDING_SETTLEMENT',
              entityType: 'BankAccount',
              entityId: meta.data.accountId,
              metadata: {
                stripeEventId: event.id,
                stripeSessionId: session.id,
                paymentStatus: session.payment_status,
              },
            },
            tx,
          );
        }
        return {
          processed: true,
          reason: `Checkout session ${session.id} is pending async payment settlement.`,
        };
      }

      const parsedMeta = checkoutMetadataSchema.safeParse(session.metadata);
      if (!parsedMeta.success) {
        return {
          processed: false,
          reason: 'Missing or invalid top-up metadata on Checkout session.',
        };
      }

      const amountMinor = parseMinorUnits(parsedMeta.data.amountMinor);
      const currency = parsedMeta.data.currency as Currency;

      // Verify Stripe session amount & currency match signed metadata
      if (session.amount_total !== null && BigInt(session.amount_total) !== amountMinor) {
        throw new Error('Stripe session amount_total mismatch against top-up metadata.');
      }
      if (session.currency && session.currency.toUpperCase() !== currency) {
        throw new Error('Stripe session currency mismatch against top-up metadata.');
      }

      const paymentIntentId =
        typeof session.payment_intent === 'string'
          ? session.payment_intent
          : (session.payment_intent?.id ?? null);

      const existingTx = await tx.ledgerTransaction.findFirst({
        where: {
          OR: [
            { stripeSessionId: session.id },
            { idempotencyKey: parsedMeta.data.topupIdempotencyKey },
            ...(paymentIntentId ? [{ stripePaymentIntentId: paymentIntentId }] : []),
          ],
        },
        select: { id: true },
      });

      if (existingTx) {
        return {
          processed: false,
          alreadyCredited: true,
          transactionId: existingTx.id,
        };
      }

      const targetAccount = await tx.bankAccount.findUnique({
        where: { id: parsedMeta.data.accountId },
        select: { id: true, userId: true, currency: true, status: true },
      });

      if (!targetAccount || targetAccount.userId !== parsedMeta.data.userId) {
        throw new Error('Target bank account not found for Checkout session user.');
      }
      if (targetAccount.currency !== currency) {
        throw new Error('Target bank account currency does not match Checkout session currency.');
      }

      const clearingAccount = await getOrCreateSystemClearingAccount(tx, currency);
      const methodLabel =
        parsedMeta.data.paymentMethodLabel || (session.payment_method_types?.join('/') ?? 'stripe');

      const ledgerResult = await postDoubleEntryInTx(tx, {
        idempotencyKey: parsedMeta.data.topupIdempotencyKey,
        type: 'TOP_UP',
        status: 'POSTED',
        currency,
        amountMinor,
        description: `Stripe test top-up (${methodLabel})`,
        fromAccountId: clearingAccount.id,
        toAccountId: targetAccount.id,
        createdByUserId: parsedMeta.data.userId,
        allowNegativeSource: true,
        stripeSessionId: session.id,
        stripePaymentIntentId: paymentIntentId,
      });

      await writeAuditLog(
        {
          actorUserId: parsedMeta.data.userId,
          targetUserId: parsedMeta.data.userId,
          action: 'STRIPE_TOPUP_CREDITED',
          entityType: 'LedgerTransaction',
          entityId: ledgerResult.transaction.id,
          metadata: {
            stripeEventId: event.id,
            stripeEventType: event.type,
            stripeSessionId: session.id,
            stripePaymentIntentId: paymentIntentId,
            accountId: targetAccount.id,
            currency,
            amountMinor: amountMinor.toString(),
          },
        },
        tx,
      );

      return {
        processed: true,
        transactionId: ledgerResult.transaction.id,
      };
    });
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2002') {
      const target = (err.meta?.target as string[] | undefined) ?? [];
      if (target.includes('id') || String(err.meta?.modelName).includes('StripeWebhookEvent')) {
        return { processed: false, duplicateEvent: true };
      }
      return { processed: false, alreadyCredited: true };
    }
    throw err;
  }
}
