import { Prisma, TransactionStatus, TransactionType } from '@prisma/client';
import { z } from 'zod';
import { prisma } from './prisma';

export const transactionFilterSchema = z.object({
  accountId: z.string().min(1).optional(),
  q: z.string().trim().max(120).optional(),
  type: z.enum(['TOP_UP', 'INTERNAL_TRANSFER', 'CARD_SPEND', 'SYSTEM_SEED']).optional(),
  status: z.enum(['PENDING', 'POSTED', 'FAILED', 'FLAGGED']).optional(),
  fromDate: z
    .string()
    .datetime({ offset: true })
    .or(z.string().regex(/^\d{4}-\d{2}-\d{2}$/))
    .optional(),
  toDate: z
    .string()
    .datetime({ offset: true })
    .or(z.string().regex(/^\d{4}-\d{2}-\d{2}$/))
    .optional(),
  minAmountMinor: z.string().regex(/^\d+$/).optional(),
  maxAmountMinor: z.string().regex(/^\d+$/).optional(),
  page: z.coerce.number().int().min(1).default(1),
  pageSize: z.coerce.number().int().min(1).max(100).default(20),
});

export type TransactionFilterInput = z.infer<typeof transactionFilterSchema>;

export async function queryUserTransactions(
  userId: string,
  filters: TransactionFilterInput,
  options: { overrideLimit?: number } = {},
) {
  const userAccounts = await prisma.bankAccount.findMany({
    where: { userId },
    select: { id: true, iban: true, currency: true },
  });

  const userAccountIds = userAccounts.map((a) => a.id);
  const userAccountSet = new Set(userAccountIds);

  if (userAccountIds.length === 0) {
    return {
      items: [],
      total: 0,
      page: filters.page,
      pageSize: filters.pageSize,
      monthlySummary: [],
    };
  }

  if (filters.accountId && !userAccountSet.has(filters.accountId)) {
    return {
      items: [],
      total: 0,
      page: filters.page,
      pageSize: filters.pageSize,
      monthlySummary: [],
    };
  }

  const scopedAccountIds = filters.accountId ? [filters.accountId] : userAccountIds;
  const whereClauses: Prisma.LedgerTransactionWhereInput[] = [
    {
      OR: [{ fromAccountId: { in: scopedAccountIds } }, { toAccountId: { in: scopedAccountIds } }],
    },
  ];

  if (filters.type) {
    whereClauses.push({ type: filters.type as TransactionType });
  }
  if (filters.status) {
    whereClauses.push({ status: filters.status as TransactionStatus });
  }
  if (filters.fromDate) {
    const d = new Date(filters.fromDate);
    if (!Number.isNaN(d.getTime())) {
      whereClauses.push({ createdAt: { gte: d } });
    }
  }
  if (filters.toDate) {
    const raw = filters.toDate;
    const d = /^\d{4}-\d{2}-\d{2}$/.test(raw) ? new Date(`${raw}T23:59:59.999Z`) : new Date(raw);
    if (!Number.isNaN(d.getTime())) {
      whereClauses.push({ createdAt: { lte: d } });
    }
  }
  if (filters.minAmountMinor) {
    whereClauses.push({ amountMinor: { gte: BigInt(filters.minAmountMinor) } });
  }
  if (filters.maxAmountMinor) {
    whereClauses.push({ amountMinor: { lte: BigInt(filters.maxAmountMinor) } });
  }
  if (filters.q && filters.q.length > 0) {
    const q = filters.q;
    whereClauses.push({
      OR: [
        { description: { contains: q, mode: 'insensitive' } },
        { fromAccount: { iban: { contains: q.replace(/\s+/g, ''), mode: 'insensitive' } } },
        { toAccount: { iban: { contains: q.replace(/\s+/g, ''), mode: 'insensitive' } } },
      ],
    });
  }

  const where: Prisma.LedgerTransactionWhereInput = { AND: whereClauses };
  const take = options.overrideLimit ?? filters.pageSize;
  const skip = options.overrideLimit ? 0 : (filters.page - 1) * filters.pageSize;

  const [total, rows] = await Promise.all([
    prisma.ledgerTransaction.count({ where }),
    prisma.ledgerTransaction.findMany({
      where,
      orderBy: { createdAt: 'desc' },
      skip,
      take,
      include: {
        fromAccount: {
          select: {
            id: true,
            iban: true,
            user: { select: { fullName: true, isSystem: true } },
          },
        },
        toAccount: {
          select: {
            id: true,
            iban: true,
            user: { select: { fullName: true, isSystem: true } },
          },
        },
      },
    }),
  ]);

  const items = rows.map((tx) => {
    const isDebit = tx.fromAccountId ? scopedAccountIds.includes(tx.fromAccountId) : false;
    const isCredit = tx.toAccountId ? scopedAccountIds.includes(tx.toAccountId) : false;
    const direction =
      isDebit && !isCredit
        ? 'DEBIT'
        : isCredit && !isDebit
          ? 'CREDIT'
          : isDebit
            ? 'DEBIT'
            : 'CREDIT';

    const counterpartyName =
      direction === 'DEBIT'
        ? tx.toAccount?.user?.isSystem
          ? 'External Clearing / Card Network'
          : (tx.toAccount?.user?.fullName ?? 'Recipient')
        : tx.fromAccount?.user?.isSystem
          ? 'Stripe / Clearing Settlement'
          : (tx.fromAccount?.user?.fullName ?? 'Sender');

    const counterpartyIban =
      direction === 'DEBIT' ? (tx.toAccount?.iban ?? null) : (tx.fromAccount?.iban ?? null);

    return {
      id: tx.id,
      type: tx.type,
      status: tx.status,
      direction,
      currency: tx.currency,
      amountMinor: tx.amountMinor.toString(),
      description: tx.description,
      counterpartyName,
      counterpartyIban,
      flaggedReason: tx.flaggedReason,
      createdAt: tx.createdAt.toISOString(),
    };
  });

  // Compute simple last-6-month income vs spending chart summary across scoped accounts (in minor units)
  const sixMonthsAgo = new Date();
  sixMonthsAgo.setUTCMonth(sixMonthsAgo.getUTCMonth() - 5);
  sixMonthsAgo.setUTCDate(1);
  sixMonthsAgo.setUTCHours(0, 0, 0, 0);

  const chartRows = await prisma.ledgerTransaction.findMany({
    where: {
      createdAt: { gte: sixMonthsAgo },
      OR: [{ fromAccountId: { in: scopedAccountIds } }, { toAccountId: { in: scopedAccountIds } }],
    },
    select: {
      createdAt: true,
      amountMinor: true,
      fromAccountId: true,
      toAccountId: true,
    },
  });

  const bucketMap = new Map<
    string,
    { month: string; incomeMinor: bigint; spendingMinor: bigint }
  >();
  for (const row of chartRows) {
    const month = row.createdAt.toISOString().slice(0, 7);
    const bucket = bucketMap.get(month) ?? { month, incomeMinor: 0n, spendingMinor: 0n };
    if (row.toAccountId && scopedAccountIds.includes(row.toAccountId)) {
      bucket.incomeMinor += row.amountMinor;
    }
    if (row.fromAccountId && scopedAccountIds.includes(row.fromAccountId)) {
      bucket.spendingMinor += row.amountMinor;
    }
    bucketMap.set(month, bucket);
  }

  const monthlySummary = [...bucketMap.values()]
    .sort((a, b) => a.month.localeCompare(b.month))
    .map((m) => ({
      month: m.month,
      incomeMinor: m.incomeMinor.toString(),
      spendingMinor: m.spendingMinor.toString(),
    }));

  return {
    items,
    total,
    page: filters.page,
    pageSize: filters.pageSize,
    monthlySummary,
  };
}
