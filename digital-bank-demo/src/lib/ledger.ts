import {
  Currency,
  EntryDirection,
  Prisma,
  PrismaClient,
  TransactionStatus,
  TransactionType,
} from '@prisma/client';
import { writeAuditLog } from './audit';
import { isValidIban, normalizeIban } from './iban';
import {
  HIGH_VALUE_FLAG_THRESHOLD_MINOR,
  VELOCITY_FLAG_PRIOR_COUNT,
  VELOCITY_WINDOW_MS,
} from './money';
import { prisma } from './prisma';

export class LedgerError extends Error {
  constructor(
    public readonly code: string,
    message: string,
    public readonly status: number = 400,
  ) {
    super(message);
    this.name = 'LedgerError';
  }
}

interface LockedAccountRow {
  id: string;
  userId: string;
  iban: string;
  currency: Currency;
  balanceMinor: bigint;
  status: 'ACTIVE' | 'FROZEN';
}

interface LockedCardRow {
  id: string;
  userId: string;
  accountId: string;
  isFrozen: boolean;
  monthlyLimitMinor: bigint;
  spentThisMonthMinor: bigint;
}

const SYSTEM_CLEARING_EMAIL = 'clearing@system.oistars.demo';

export function getSystemClearingIban(currency: Currency): string {
  return `SYS-CLEARING-${currency}`;
}

export async function getOrCreateSystemClearingAccount(
  tx: Prisma.TransactionClient,
  currency: Currency,
): Promise<{ id: string; iban: string; userId: string }> {
  let systemUser = await tx.user.findUnique({
    where: { email: SYSTEM_CLEARING_EMAIL },
    select: { id: true },
  });

  if (!systemUser) {
    systemUser = await tx.user.create({
      data: {
        email: SYSTEM_CLEARING_EMAIL,
        passwordHash: 'SYSTEM_ACCOUNT_LOGIN_DISABLED',
        fullName: 'System Settlement Clearing',
        role: 'ADMIN',
        isSystem: true,
      },
      select: { id: true },
    });
  }

  const clearingIban = getSystemClearingIban(currency);
  let account = await tx.bankAccount.findUnique({
    where: { iban: clearingIban },
    select: { id: true, iban: true, userId: true },
  });

  if (!account) {
    account = await tx.bankAccount.create({
      data: {
        userId: systemUser.id,
        iban: clearingIban,
        currency,
        balanceMinor: 0n,
        status: 'ACTIVE',
        isPrimary: false,
      },
      select: { id: true, iban: true, userId: true },
    });
  }

  return account;
}

/**
 * Acquires row-level PostgreSQL locks (SELECT ... FOR UPDATE) in deterministic sorted ID order
 * to prevent double-spend races and concurrent transfer deadlocks.
 */
export async function lockAccountsForUpdate(
  tx: Prisma.TransactionClient,
  accountIds: string[],
): Promise<Map<string, LockedAccountRow>> {
  const sortedIds = [...new Set(accountIds)].sort((a, b) => a.localeCompare(b));
  if (sortedIds.length === 0) {
    return new Map();
  }

  const rows = await tx.$queryRaw<LockedAccountRow[]>(Prisma.sql`
    SELECT "id", "userId", "iban", "currency", "balanceMinor", "status"
    FROM "BankAccount"
    WHERE "id" IN (${Prisma.join(sortedIds)})
    ORDER BY "id" ASC
    FOR UPDATE
  `);

  const map = new Map<string, LockedAccountRow>();
  for (const row of rows) {
    map.set(row.id, {
      ...row,
      balanceMinor: BigInt(row.balanceMinor),
    });
  }
  return map;
}

export interface DoubleEntryParams {
  idempotencyKey: string;
  type: TransactionType;
  status?: TransactionStatus;
  currency: Currency;
  amountMinor: bigint;
  description: string;
  fromAccountId: string;
  toAccountId: string;
  createdByUserId: string;
  allowNegativeSource?: boolean;
  stripeSessionId?: string | null;
  stripePaymentIntentId?: string | null;
  flaggedReason?: string | null;
}

/**
 * Writes a balanced double-entry transaction (DEBIT + CREDIT) under row-level locks.
 * Expects account locks to already be held OR acquires them in deterministic sorted order.
 */
export async function postDoubleEntryInTx(tx: Prisma.TransactionClient, params: DoubleEntryParams) {
  if (params.amountMinor <= 0n) {
    throw new LedgerError('INVALID_AMOUNT', 'Transaction amount must be positive.', 400);
  }
  if (params.fromAccountId === params.toAccountId) {
    throw new LedgerError(
      'SELF_TRANSFER',
      'Source and destination accounts cannot be identical.',
      400,
    );
  }

  const locked = await lockAccountsForUpdate(tx, [params.fromAccountId, params.toAccountId]);
  const fromAccount = locked.get(params.fromAccountId);
  const toAccount = locked.get(params.toAccountId);

  if (!fromAccount || !toAccount) {
    throw new LedgerError('ACCOUNT_NOT_FOUND', 'Account not found during settlement lock.', 404);
  }

  if (fromAccount.currency !== params.currency || toAccount.currency !== params.currency) {
    throw new LedgerError(
      'CURRENCY_MISMATCH',
      'Cross-currency transfers are not supported on direct accounts.',
      400,
    );
  }

  if (!params.allowNegativeSource && fromAccount.balanceMinor < params.amountMinor) {
    throw new LedgerError('INSUFFICIENT_FUNDS', 'Insufficient account balance.', 422);
  }

  const fromBalanceAfter = fromAccount.balanceMinor - params.amountMinor;
  const toBalanceAfter = toAccount.balanceMinor + params.amountMinor;

  await tx.bankAccount.update({
    where: { id: fromAccount.id },
    data: { balanceMinor: fromBalanceAfter },
  });

  await tx.bankAccount.update({
    where: { id: toAccount.id },
    data: { balanceMinor: toBalanceAfter },
  });

  const transaction = await tx.ledgerTransaction.create({
    data: {
      idempotencyKey: params.idempotencyKey,
      type: params.type,
      status: params.status ?? 'POSTED',
      currency: params.currency,
      amountMinor: params.amountMinor,
      description: params.description,
      fromAccountId: fromAccount.id,
      toAccountId: toAccount.id,
      stripeSessionId: params.stripeSessionId ?? null,
      stripePaymentIntentId: params.stripePaymentIntentId ?? null,
      flaggedReason: params.flaggedReason ?? null,
      createdByUserId: params.createdByUserId,
      entries: {
        create: [
          {
            accountId: fromAccount.id,
            direction: EntryDirection.DEBIT,
            amountMinor: params.amountMinor,
            currency: params.currency,
            balanceAfterMinor: fromBalanceAfter,
          },
          {
            accountId: toAccount.id,
            direction: EntryDirection.CREDIT,
            amountMinor: params.amountMinor,
            currency: params.currency,
            balanceAfterMinor: toBalanceAfter,
          },
        ],
      },
    },
    include: {
      entries: true,
    },
  });

  return {
    transaction,
    fromBalanceAfter,
    toBalanceAfter,
  };
}

export interface InternalTransferInput {
  userId: string;
  fromAccountId: string;
  toIban: string;
  amountMinor: bigint;
  description: string;
  idempotencyKey: string;
  ipAddress?: string | null;
}

export async function executeInternalTransfer(
  input: InternalTransferInput,
  db: PrismaClient = prisma,
) {
  if (input.amountMinor <= 0n) {
    throw new LedgerError('INVALID_AMOUNT', 'Transfer amount must be greater than zero.', 400);
  }
  const normalizedToIban = normalizeIban(input.toIban);
  if (!isValidIban(normalizedToIban)) {
    throw new LedgerError('INVALID_IBAN', 'Destination IBAN failed checksum validation.', 400);
  }
  if (!input.idempotencyKey || input.idempotencyKey.trim().length < 8) {
    throw new LedgerError('INVALID_IDEMPOTENCY_KEY', 'A valid Idempotency-Key is required.', 400);
  }

  const trimmedDescription = input.description.trim().slice(0, 140) || 'Internal IBAN transfer';

  const existingByKey = await db.ledgerTransaction.findUnique({
    where: { idempotencyKey: input.idempotencyKey },
    include: {
      entries: true,
      toAccount: { select: { iban: true } },
    },
  });

  if (existingByKey) {
    if (
      existingByKey.createdByUserId !== input.userId ||
      existingByKey.fromAccountId !== input.fromAccountId ||
      existingByKey.amountMinor !== input.amountMinor ||
      existingByKey.toAccount?.iban !== normalizedToIban
    ) {
      throw new LedgerError(
        'IDEMPOTENCY_CONFLICT',
        'Idempotency-Key was already used with different transfer parameters.',
        409,
      );
    }
    return { transaction: existingByKey, idempotentReplay: true };
  }

  try {
    return await db.$transaction(async (tx) => {
      const recipientAccount = await tx.bankAccount.findUnique({
        where: { iban: normalizedToIban },
        include: {
          user: {
            select: { id: true, fullName: true, isSystem: true, isFrozen: true, deletedAt: true },
          },
        },
      });

      if (!recipientAccount || recipientAccount.user.isSystem || recipientAccount.user.deletedAt) {
        throw new LedgerError(
          'RECIPIENT_NOT_FOUND',
          'Recipient IBAN was not found in this bank.',
          404,
        );
      }

      if (recipientAccount.id === input.fromAccountId) {
        throw new LedgerError('SELF_TRANSFER', 'Cannot transfer funds to the same account.', 400);
      }

      const senderUser = await tx.user.findUnique({
        where: { id: input.userId },
        select: { id: true, isFrozen: true, deletedAt: true },
      });

      if (!senderUser || senderUser.deletedAt || senderUser.isFrozen) {
        throw new LedgerError('ACCOUNT_FROZEN', 'Your account is frozen or unavailable.', 403);
      }

      const locked = await lockAccountsForUpdate(tx, [input.fromAccountId, recipientAccount.id]);
      const fromAccount = locked.get(input.fromAccountId);
      const toAccount = locked.get(recipientAccount.id);

      if (!fromAccount || fromAccount.userId !== input.userId) {
        throw new LedgerError(
          'FORBIDDEN_ACCOUNT',
          'Source account does not belong to your profile.',
          403,
        );
      }
      if (!toAccount) {
        throw new LedgerError('RECIPIENT_NOT_FOUND', 'Recipient account is unavailable.', 404);
      }
      if (fromAccount.status === 'FROZEN') {
        throw new LedgerError('ACCOUNT_FROZEN', 'Source account is currently frozen.', 403);
      }
      if (toAccount.status === 'FROZEN' || recipientAccount.user.isFrozen) {
        throw new LedgerError(
          'RECIPIENT_FROZEN',
          'Recipient account is frozen and cannot receive transfers.',
          403,
        );
      }
      if (fromAccount.currency !== toAccount.currency) {
        throw new LedgerError(
          'CURRENCY_MISMATCH',
          `Currency mismatch: source is ${fromAccount.currency}, destination is ${toAccount.currency}.`,
          400,
        );
      }
      if (fromAccount.balanceMinor < input.amountMinor) {
        throw new LedgerError('INSUFFICIENT_FUNDS', 'Insufficient funds for this transfer.', 422);
      }

      // Check AML / risk flagging criteria inside the serialized transfer lock window
      const reasons: string[] = [];
      if (input.amountMinor > HIGH_VALUE_FLAG_THRESHOLD_MINOR) {
        reasons.push('AMOUNT_OVER_5000');
      }

      const windowStart = new Date(Date.now() - VELOCITY_WINDOW_MS);
      const recentTransferCount = await tx.ledgerTransaction.count({
        where: {
          createdByUserId: input.userId,
          type: 'INTERNAL_TRANSFER',
          createdAt: { gte: windowStart },
        },
      });
      if (recentTransferCount >= VELOCITY_FLAG_PRIOR_COUNT) {
        reasons.push('MORE_THAN_5_IN_10_MIN');
      }

      const flaggedReason = reasons.length > 0 ? reasons.join(',') : null;
      const status: TransactionStatus = flaggedReason ? 'FLAGGED' : 'POSTED';

      const result = await postDoubleEntryInTx(tx, {
        idempotencyKey: input.idempotencyKey,
        type: 'INTERNAL_TRANSFER',
        status,
        currency: fromAccount.currency,
        amountMinor: input.amountMinor,
        description: trimmedDescription,
        fromAccountId: fromAccount.id,
        toAccountId: toAccount.id,
        createdByUserId: input.userId,
        allowNegativeSource: false,
        flaggedReason,
      });

      await writeAuditLog(
        {
          actorUserId: input.userId,
          targetUserId: recipientAccount.user.id,
          action: flaggedReason ? 'TRANSFER_FLAGGED' : 'TRANSFER_EXECUTED',
          entityType: 'LedgerTransaction',
          entityId: result.transaction.id,
          metadata: {
            fromAccountId: fromAccount.id,
            toAccountId: toAccount.id,
            toIban: normalizedToIban,
            currency: fromAccount.currency,
            amountMinor: input.amountMinor.toString(),
            status,
            flaggedReason,
          },
          ipAddress: input.ipAddress ?? null,
        },
        tx,
      );

      return {
        transaction: result.transaction,
        fromBalanceAfter: result.fromBalanceAfter,
        recipientName: recipientAccount.user.fullName,
        idempotentReplay: false,
      };
    });
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2002') {
      const replay = await db.ledgerTransaction.findUnique({
        where: { idempotencyKey: input.idempotencyKey },
        include: {
          entries: true,
          toAccount: { select: { iban: true } },
        },
      });
      if (
        replay &&
        replay.createdByUserId === input.userId &&
        replay.fromAccountId === input.fromAccountId &&
        replay.amountMinor === input.amountMinor &&
        replay.toAccount?.iban === normalizedToIban
      ) {
        return { transaction: replay, idempotentReplay: true };
      }
      throw new LedgerError(
        'IDEMPOTENCY_CONFLICT',
        'Idempotency-Key conflict with a concurrent transfer request.',
        409,
      );
    }
    throw err;
  }
}

export interface CardSpendInput {
  userId: string;
  cardId: string;
  amountMinor: bigint;
  merchantName: string;
  idempotencyKey: string;
  ipAddress?: string | null;
}

export async function executeCardSpend(input: CardSpendInput, db: PrismaClient = prisma) {
  if (input.amountMinor <= 0n) {
    throw new LedgerError('INVALID_AMOUNT', 'Card purchase amount must be greater than zero.', 400);
  }

  return db.$transaction(async (tx) => {
    const cards = await tx.$queryRaw<LockedCardRow[]>(Prisma.sql`
      SELECT "id", "userId", "accountId", "isFrozen", "monthlyLimitMinor", "spentThisMonthMinor"
      FROM "VirtualCard"
      WHERE "id" = ${input.cardId}
      FOR UPDATE
    `);

    const card = cards[0];
    if (!card || card.userId !== input.userId) {
      throw new LedgerError('CARD_NOT_FOUND', 'Virtual card not found.', 404);
    }
    if (card.isFrozen) {
      throw new LedgerError('CARD_FROZEN', 'This virtual card is frozen.', 403);
    }

    const monthlyLimit = BigInt(card.monthlyLimitMinor);
    const spentThisMonth = BigInt(card.spentThisMonthMinor);
    if (spentThisMonth + input.amountMinor > monthlyLimit) {
      throw new LedgerError(
        'CARD_LIMIT_EXCEEDED',
        'Purchase exceeds this card’s monthly spending limit.',
        422,
      );
    }

    const linkedAccount = await tx.bankAccount.findUnique({
      where: { id: card.accountId },
      select: { id: true, currency: true, status: true },
    });
    if (!linkedAccount) {
      throw new LedgerError('ACCOUNT_NOT_FOUND', 'Linked bank account not found.', 404);
    }
    if (linkedAccount.status === 'FROZEN') {
      throw new LedgerError('ACCOUNT_FROZEN', 'Linked bank account is frozen.', 403);
    }

    const clearingAccount = await getOrCreateSystemClearingAccount(tx, linkedAccount.currency);
    const result = await postDoubleEntryInTx(tx, {
      idempotencyKey: input.idempotencyKey,
      type: 'CARD_SPEND',
      status: 'POSTED',
      currency: linkedAccount.currency,
      amountMinor: input.amountMinor,
      description: `Card spend: ${input.merchantName.trim().slice(0, 100)}`,
      fromAccountId: linkedAccount.id,
      toAccountId: clearingAccount.id,
      createdByUserId: input.userId,
      allowNegativeSource: false,
    });

    await tx.virtualCard.update({
      where: { id: card.id },
      data: { spentThisMonthMinor: spentThisMonth + input.amountMinor },
    });

    await writeAuditLog(
      {
        actorUserId: input.userId,
        targetUserId: input.userId,
        action: 'CARD_SPEND_POSTED',
        entityType: 'VirtualCard',
        entityId: card.id,
        metadata: {
          merchant: input.merchantName,
          amountMinor: input.amountMinor.toString(),
          currency: linkedAccount.currency,
        },
        ipAddress: input.ipAddress ?? null,
      },
      tx,
    );

    return result;
  });
}
