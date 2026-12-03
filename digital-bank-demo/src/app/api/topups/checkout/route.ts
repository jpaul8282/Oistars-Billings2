import { NextRequest, NextResponse } from 'next/server';
import type Stripe from 'stripe';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { getAppOrigin } from '@/lib/env';
import { parseMinorUnits } from '@/lib/money';
import { prisma } from '@/lib/prisma';
import { checkRateLimit } from '@/lib/rate-limit';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';
import { getStripeClient, isStripeConfigured } from '@/lib/stripe';

const MIN_TOPUP_MINOR = 100n; // €1.00 / $1.00 / £1.00
const MAX_TOPUP_MINOR = 1_000_000n; // €10,000.00 max demo top-up per checkout

const checkoutSchema = z.object({
  accountId: z.string().min(1),
  amountMinor: z.union([z.number().int().positive(), z.string().regex(/^\d+$/)]),
  paymentMethod: z.enum(['ideal', 'card', 'sepa_debit', 'all']).default('all'),
  idempotencyKey: z.string().trim().min(8).max(128).optional(),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function POST(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const guard = await requireAuth(req, { require2FA: true });
  if ('error' in guard) return guard.error;
  const { auth } = guard;

  const ip = getClientIp(req);
  const rl = checkRateLimit(`topup:user:${auth.user.id}`, 10, 60 * 1000);
  if (!rl.allowed) {
    return NextResponse.json(
      { error: 'Too many top-up attempts. Please wait a moment.' },
      { status: 429, headers: { ...corsHeaders, 'Retry-After': String(rl.retryAfterSeconds) } },
    );
  }

  if (!isStripeConfigured()) {
    return NextResponse.json(
      {
        error:
          'Stripe test mode is not configured. Set STRIPE_SECRET_KEY (sk_test_...) in your environment.',
        code: 'STRIPE_NOT_CONFIGURED',
      },
      { status: 503, headers: corsHeaders },
    );
  }

  let body: unknown;
  try {
    body = await req.json();
  } catch {
    return NextResponse.json(
      { error: 'Invalid JSON payload.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const parsed = checkoutSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const idempotencyKey = req.headers.get('idempotency-key')?.trim() || parsed.data.idempotencyKey;
  if (!idempotencyKey || idempotencyKey.length < 8 || idempotencyKey.length > 128) {
    return NextResponse.json(
      { error: 'An Idempotency-Key (header or body, 8–128 chars) is required.' },
      { status: 400, headers: corsHeaders },
    );
  }

  let amountMinor: bigint;
  try {
    amountMinor = parseMinorUnits(parsed.data.amountMinor);
  } catch (err) {
    return NextResponse.json(
      { error: err instanceof Error ? err.message : 'Invalid amount.' },
      { status: 400, headers: corsHeaders },
    );
  }

  if (amountMinor < MIN_TOPUP_MINOR || amountMinor > MAX_TOPUP_MINOR) {
    return NextResponse.json(
      { error: 'Top-up amount must be between 1.00 and 10,000.00 in account currency.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const account = await prisma.bankAccount.findUnique({
    where: { id: parsed.data.accountId },
    select: { id: true, userId: true, iban: true, currency: true, status: true },
  });

  if (!account || account.userId !== auth.user.id) {
    return NextResponse.json(
      { error: 'Bank account not found.' },
      { status: 404, headers: corsHeaders },
    );
  }

  if (account.status === 'FROZEN') {
    return NextResponse.json(
      { error: 'Cannot top up a frozen bank account.' },
      { status: 403, headers: corsHeaders },
    );
  }

  if (
    account.currency !== 'EUR' &&
    (parsed.data.paymentMethod === 'ideal' || parsed.data.paymentMethod === 'sepa_debit')
  ) {
    return NextResponse.json(
      { error: 'iDEAL and SEPA Direct Debit are only available for EUR accounts.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const existingCredited = await prisma.ledgerTransaction.findUnique({
    where: { idempotencyKey },
    select: { id: true, stripeSessionId: true },
  });
  if (existingCredited) {
    return NextResponse.json(
      { error: 'This top-up idempotency key has already been settled.' },
      { status: 409, headers: corsHeaders },
    );
  }

  const paymentMethodTypes: Stripe.Checkout.SessionCreateParams.PaymentMethodType[] =
    account.currency === 'EUR'
      ? parsed.data.paymentMethod === 'all'
        ? ['card', 'ideal', 'sepa_debit']
        : [parsed.data.paymentMethod]
      : ['card'];

  const metadata = {
    userId: auth.user.id,
    accountId: account.id,
    currency: account.currency,
    amountMinor: amountMinor.toString(),
    topupIdempotencyKey: idempotencyKey,
    paymentMethodLabel: parsed.data.paymentMethod,
  };

  const stripe = getStripeClient();
  const origin = getAppOrigin();

  const session = await stripe.checkout.sessions.create(
    {
      mode: 'payment',
      customer_email: auth.user.email,
      payment_method_types: paymentMethodTypes,
      line_items: [
        {
          quantity: 1,
          price_data: {
            currency: account.currency.toLowerCase(),
            unit_amount: Number(amountMinor),
            product_data: {
              name: `Oistars Bank Demo Top-Up (${account.currency})`,
              description: `Credited to IBAN ${account.iban} only after Stripe webhook verification`,
            },
          },
        },
      ],
      metadata,
      payment_intent_data: {
        metadata,
      },
      success_url: `${origin}/dashboard?topup=success&session_id={CHECKOUT_SESSION_ID}`,
      cancel_url: `${origin}/dashboard?topup=cancelled`,
    },
    {
      idempotencyKey: `checkout_${idempotencyKey}`,
    },
  );

  await writeAuditLog({
    actorUserId: auth.user.id,
    targetUserId: auth.user.id,
    action: 'STRIPE_TOPUP_CHECKOUT_CREATED',
    entityType: 'BankAccount',
    entityId: account.id,
    metadata: {
      stripeSessionId: session.id,
      currency: account.currency,
      amountMinor: amountMinor.toString(),
      paymentMethodTypes,
      idempotencyKey,
    },
    ipAddress: ip,
  });

  return NextResponse.json(
    {
      sessionId: session.id,
      checkoutUrl: session.url,
    },
    { status: 201, headers: corsHeaders },
  );
}
