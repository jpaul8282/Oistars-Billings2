import { Prisma, type PrismaClient } from '@prisma/client';
import type Stripe from 'stripe';
import { describe, expect, it } from 'vitest';
import { generateDemoIban } from '@/lib/iban';
import { executeCardSpend, executeInternalTransfer, LedgerError } from '@/lib/ledger';
import { processVerifiedStripeEvent } from '@/lib/stripe-webhook';

interface MemUser {
  id: string;
  email: string;
  passwordHash: string;
  fullName: string;
  role: 'CUSTOMER' | 'ADMIN';
  isSystem: boolean;
  isFrozen: boolean;
  deletedAt: Date | null;
}

interface MemAccount {
  id: string;
  userId: string;
  iban: string;
  currency: 'EUR' | 'USD' | 'GBP';
  balanceMinor: bigint;
  status: 'ACTIVE' | 'FROZEN';
  isPrimary: boolean;
}

interface MemTx {
  id: string;
  idempotencyKey: string;
  type: 'TOP_UP' | 'INTERNAL_TRANSFER' | 'CARD_SPEND' | 'SYSTEM_SEED';
  status: 'PENDING' | 'POSTED' | 'FAILED' | 'FLAGGED';
  currency: 'EUR' | 'USD' | 'GBP';
  amountMinor: bigint;
  description: string;
  fromAccountId: string | null;
  toAccountId: string | null;
  stripeSessionId: string | null;
  stripePaymentIntentId: string | null;
  flaggedReason: string | null;
  createdByUserId: string;
  createdAt: Date;
}

interface MemEntry {
  id: string;
  transactionId: string;
  accountId: string;
  direction: 'DEBIT' | 'CREDIT';
  amountMinor: bigint;
  currency: 'EUR' | 'USD' | 'GBP';
  balanceAfterMinor: bigint;
  createdAt: Date;
}

interface MemCard {
  id: string;
  userId: string;
  accountId: string;
  isFrozen: boolean;
  monthlyLimitMinor: bigint;
  spentThisMonthMinor: bigint;
}

function createInMemoryBankDb() {
  const users = new Map<string, MemUser>();
  const accounts = new Map<string, MemAccount>();
  const transactions = new Map<string, MemTx>();
  const entries: MemEntry[] = [];
  const cards = new Map<string, MemCard>();
  const webhookEvents = new Map<string, { id: string; type: string; payloadHash: string }>();
  const auditLogs: Array<{ action: string; entityId: string | null; metadata: unknown }> = [];
  const rawSqlQueries: string[] = [];

  let seq = 1;
  const nextId = (prefix: string) => `${prefix}_${seq++}`;

  const client = {
    $transaction: async <T>(fn: (tx: unknown) => Promise<T>): Promise<T> => {
      return fn(client);
    },
    $queryRaw: async (query: { strings?: readonly string[]; values?: unknown[] }) => {
      const sqlText = Array.isArray(query?.strings) ? query.strings.join('?') : String(query);
      rawSqlQueries.push(sqlText);
      const values = Array.isArray(query?.values) ? query.values : [];

      if (sqlText.includes('FROM "VirtualCard"') && sqlText.includes('FOR UPDATE')) {
        const cardId = String(values[0] ?? '');
        const card = cards.get(cardId);
        return card ? [{ ...card }] : [];
      }

      if (sqlText.includes('FROM "BankAccount"') && sqlText.includes('FOR UPDATE')) {
        const ids = new Set(values.map(String));
        return [...accounts.values()]
          .filter((a) => ids.has(a.id))
          .sort((a, b) => a.id.localeCompare(b.id))
          .map((a) => ({ ...a }));
      }
      return [];
    },
    user: {
      findUnique: async ({ where }: { where: { id?: string; email?: string } }) => {
        if (where.id) return users.get(where.id) ?? null;
        if (where.email) {
          return [...users.values()].find((u) => u.email === where.email) ?? null;
        }
        return null;
      },
      create: async ({ data }: { data: Partial<MemUser> }) => {
        const u: MemUser = {
          id: data.id ?? nextId('usr'),
          email: data.email!,
          passwordHash: data.passwordHash ?? 'hash',
          fullName: data.fullName ?? 'User',
          role: data.role ?? 'CUSTOMER',
          isSystem: data.isSystem ?? false,
          isFrozen: false,
          deletedAt: null,
        };
        users.set(u.id, u);
        return u;
      },
    },
    bankAccount: {
      findUnique: async ({
        where,
        include,
      }: {
        where: { id?: string; iban?: string };
        include?: { user?: unknown };
      }) => {
        const acc = where.id
          ? accounts.get(where.id)
          : [...accounts.values()].find((a) => a.iban === where.iban);
        if (!acc) return null;
        if (include?.user) {
          return { ...acc, user: users.get(acc.userId)! };
        }
        return acc;
      },
      create: async ({ data }: { data: Partial<MemAccount> }) => {
        const acc: MemAccount = {
          id: data.id ?? nextId('acc'),
          userId: data.userId!,
          iban: data.iban!,
          currency: data.currency ?? 'EUR',
          balanceMinor: data.balanceMinor ?? 0n,
          status: data.status ?? 'ACTIVE',
          isPrimary: data.isPrimary ?? false,
        };
        accounts.set(acc.id, acc);
        return acc;
      },
      update: async ({
        where,
        data,
      }: {
        where: { id: string };
        data: { balanceMinor: bigint };
      }) => {
        const acc = accounts.get(where.id)!;
        acc.balanceMinor = data.balanceMinor;
        return acc;
      },
    },
    ledgerTransaction: {
      findUnique: async ({
        where,
        include,
      }: {
        where: { idempotencyKey?: string };
        include?: { entries?: boolean; toAccount?: unknown };
      }) => {
        const tx = [...transactions.values()].find(
          (t) => t.idempotencyKey === where.idempotencyKey,
        );
        if (!tx) return null;
        return {
          ...tx,
          entries: include?.entries ? entries.filter((e) => e.transactionId === tx.id) : undefined,
          toAccount:
            include?.toAccount && tx.toAccountId ? (accounts.get(tx.toAccountId) ?? null) : null,
        };
      },
      findFirst: async ({ where }: { where: { OR?: Array<Record<string, unknown>> } }) => {
        const conditions = where.OR ?? [];
        return (
          [...transactions.values()].find((t) =>
            conditions.some(
              (c) =>
                (c.stripeSessionId && t.stripeSessionId === c.stripeSessionId) ||
                (c.idempotencyKey && t.idempotencyKey === c.idempotencyKey) ||
                (c.stripePaymentIntentId && t.stripePaymentIntentId === c.stripePaymentIntentId),
            ),
          ) ?? null
        );
      },
      count: async ({
        where,
      }: {
        where: { createdByUserId?: string; type?: string; createdAt?: { gte?: Date } };
      }) => {
        return [...transactions.values()].filter(
          (t) =>
            (!where.createdByUserId || t.createdByUserId === where.createdByUserId) &&
            (!where.type || t.type === where.type) &&
            (!where.createdAt?.gte || t.createdAt >= where.createdAt.gte),
        ).length;
      },
      create: async ({
        data,
      }: {
        data: Omit<MemTx, 'id' | 'createdAt'> & {
          entries: { create: Array<Omit<MemEntry, 'id' | 'transactionId' | 'createdAt'>> };
        };
      }) => {
        const tx: MemTx = {
          id: nextId('tx'),
          idempotencyKey: data.idempotencyKey,
          type: data.type,
          status: data.status,
          currency: data.currency,
          amountMinor: data.amountMinor,
          description: data.description,
          fromAccountId: data.fromAccountId ?? null,
          toAccountId: data.toAccountId ?? null,
          stripeSessionId: data.stripeSessionId ?? null,
          stripePaymentIntentId: data.stripePaymentIntentId ?? null,
          flaggedReason: data.flaggedReason ?? null,
          createdByUserId: data.createdByUserId,
          createdAt: new Date(),
        };
        transactions.set(tx.id, tx);

        const createdEntries = data.entries.create.map((e) => {
          const entry: MemEntry = {
            id: nextId('ent'),
            transactionId: tx.id,
            accountId: e.accountId,
            direction: e.direction,
            amountMinor: e.amountMinor,
            currency: e.currency,
            balanceAfterMinor: e.balanceAfterMinor,
            createdAt: tx.createdAt,
          };
          entries.push(entry);
          return entry;
        });

        return { ...tx, entries: createdEntries };
      },
    },
    virtualCard: {
      update: async ({
        where,
        data,
      }: {
        where: { id: string };
        data: { spentThisMonthMinor: bigint };
      }) => {
        const card = cards.get(where.id)!;
        card.spentThisMonthMinor = data.spentThisMonthMinor;
        return card;
      },
    },
    stripeWebhookEvent: {
      create: async ({ data }: { data: { id: string; type: string; payloadHash: string } }) => {
        if (webhookEvents.has(data.id)) {
          throw new Prisma.PrismaClientKnownRequestError('Unique constraint failed', {
            code: 'P2002',
            clientVersion: '6.19.3',
            meta: { modelName: 'StripeWebhookEvent', target: ['id'] },
          });
        }
        webhookEvents.set(data.id, data);
        return data;
      },
    },
    auditLog: {
      create: async ({
        data,
      }: {
        data: { action: string; entityId?: string | null; metadata?: unknown };
      }) => {
        auditLogs.push({
          action: data.action,
          entityId: data.entityId ?? null,
          metadata: data.metadata ?? {},
        });
        return data;
      },
    },
  };

  return {
    db: client as unknown as PrismaClient,
    users,
    accounts,
    transactions,
    entries,
    cards,
    auditLogs,
    rawSqlQueries,
  };
}

describe('Double-entry ledger, row-level locks, transfers & Stripe webhook idempotency', () => {
  it('writes balanced DEBIT/CREDIT rows with SELECT ... FOR UPDATE and preserves total balance', async () => {
    const store = createInMemoryBankDb();
    const aliceIban = generateDemoIban('NL', '0000010001');
    const bobIban = generateDemoIban('NL', '0000020001');

    store.users.set('u_alice', {
      id: 'u_alice',
      email: 'alice@demo.nl',
      passwordHash: 'h',
      fullName: 'Alice',
      role: 'CUSTOMER',
      isSystem: false,
      isFrozen: false,
      deletedAt: null,
    });
    store.users.set('u_bob', {
      id: 'u_bob',
      email: 'bob@demo.nl',
      passwordHash: 'h',
      fullName: 'Bob',
      role: 'CUSTOMER',
      isSystem: false,
      isFrozen: false,
      deletedAt: null,
    });

    store.accounts.set('acc_b', {
      id: 'acc_b',
      userId: 'u_alice',
      iban: aliceIban,
      currency: 'EUR',
      balanceMinor: 100_000n,
      status: 'ACTIVE',
      isPrimary: true,
    });
    store.accounts.set('acc_a', {
      id: 'acc_a',
      userId: 'u_bob',
      iban: bobIban,
      currency: 'EUR',
      balanceMinor: 25_000n,
      status: 'ACTIVE',
      isPrimary: true,
    });

    const res = await executeInternalTransfer(
      {
        userId: 'u_alice',
        fromAccountId: 'acc_b',
        toIban: bobIban,
        amountMinor: 30_000n,
        description: 'Dinner split',
        idempotencyKey: 'idem-transfer-001',
      },
      store.db,
    );

    expect(res.idempotentReplay).toBe(false);
    expect(store.accounts.get('acc_b')?.balanceMinor).toBe(70_000n);
    expect(store.accounts.get('acc_a')?.balanceMinor).toBe(55_000n);

    expect(store.entries).toHaveLength(2);
    const debit = store.entries.find((e) => e.direction === 'DEBIT');
    const credit = store.entries.find((e) => e.direction === 'CREDIT');
    expect(debit?.amountMinor).toBe(30_000n);
    expect(credit?.amountMinor).toBe(30_000n);
    expect(debit?.balanceAfterMinor).toBe(70_000n);
    expect(credit?.balanceAfterMinor).toBe(55_000n);

    expect(
      store.rawSqlQueries.some((q) => q.includes('ORDER BY "id" ASC') && q.includes('FOR UPDATE')),
    ).toBe(true);
  });

  it('enforces idempotency replay and rejects conflicting idempotency reuse', async () => {
    const store = createInMemoryBankDb();
    const bobIban = generateDemoIban('NL', '0000020002');
    store.users.set('u1', {
      id: 'u1',
      email: 'a@demo.nl',
      passwordHash: 'h',
      fullName: 'A',
      role: 'CUSTOMER',
      isSystem: false,
      isFrozen: false,
      deletedAt: null,
    });
    store.users.set('u2', {
      id: 'u2',
      email: 'b@demo.nl',
      passwordHash: 'h',
      fullName: 'B',
      role: 'CUSTOMER',
      isSystem: false,
      isFrozen: false,
      deletedAt: null,
    });
    store.accounts.set('acc1', {
      id: 'acc1',
      userId: 'u1',
      iban: generateDemoIban('NL', '0000010002'),
      currency: 'EUR',
      balanceMinor: 50_000n,
      status: 'ACTIVE',
      isPrimary: true,
    });
    store.accounts.set('acc2', {
      id: 'acc2',
      userId: 'u2',
      iban: bobIban,
      currency: 'EUR',
      balanceMinor: 0n,
      status: 'ACTIVE',
      isPrimary: true,
    });

    await executeInternalTransfer(
      {
        userId: 'u1',
        fromAccountId: 'acc1',
        toIban: bobIban,
        amountMinor: 10_000n,
        description: 'Payment',
        idempotencyKey: 'idem-replay-key-123',
      },
      store.db,
    );

    const replay = await executeInternalTransfer(
      {
        userId: 'u1',
        fromAccountId: 'acc1',
        toIban: bobIban,
        amountMinor: 10_000n,
        description: 'Payment',
        idempotencyKey: 'idem-replay-key-123',
      },
      store.db,
    );

    expect(replay.idempotentReplay).toBe(true);
    expect(store.accounts.get('acc1')?.balanceMinor).toBe(40_000n);
    expect(store.accounts.get('acc2')?.balanceMinor).toBe(10_000n);

    await expect(
      executeInternalTransfer(
        {
          userId: 'u1',
          fromAccountId: 'acc1',
          toIban: bobIban,
          amountMinor: 15_000n,
          description: 'Payment',
          idempotencyKey: 'idem-replay-key-123',
        },
        store.db,
      ),
    ).rejects.toMatchObject({ code: 'IDEMPOTENCY_CONFLICT' });
  });

  it('rejects insufficient funds and flags high-value (>€5,000) or velocity (>5 in 10m) transfers', async () => {
    const store = createInMemoryBankDb();
    const bobIban = generateDemoIban('NL', '0000020003');
    store.users.set('u1', {
      id: 'u1',
      email: 'a@demo.nl',
      passwordHash: 'h',
      fullName: 'A',
      role: 'CUSTOMER',
      isSystem: false,
      isFrozen: false,
      deletedAt: null,
    });
    store.users.set('u2', {
      id: 'u2',
      email: 'b@demo.nl',
      passwordHash: 'h',
      fullName: 'B',
      role: 'CUSTOMER',
      isSystem: false,
      isFrozen: false,
      deletedAt: null,
    });
    store.accounts.set('acc1', {
      id: 'acc1',
      userId: 'u1',
      iban: generateDemoIban('NL', '0000010003'),
      currency: 'EUR',
      balanceMinor: 1_000_000n,
      status: 'ACTIVE',
      isPrimary: true,
    });
    store.accounts.set('acc2', {
      id: 'acc2',
      userId: 'u2',
      iban: bobIban,
      currency: 'EUR',
      balanceMinor: 0n,
      status: 'ACTIVE',
      isPrimary: true,
    });

    await expect(
      executeInternalTransfer(
        {
          userId: 'u1',
          fromAccountId: 'acc1',
          toIban: bobIban,
          amountMinor: 2_000_000n,
          description: 'Too high',
          idempotencyKey: 'idem-overdraft-001',
        },
        store.db,
      ),
    ).rejects.toBeInstanceOf(LedgerError);

    // High-value (> €5,000 = 500,000 cents)
    const highValue = await executeInternalTransfer(
      {
        userId: 'u1',
        fromAccountId: 'acc1',
        toIban: bobIban,
        amountMinor: 500_001n,
        description: 'Large equipment invoice',
        idempotencyKey: 'idem-highval-001',
      },
      store.db,
    );
    expect(highValue.transaction.status).toBe('FLAGGED');
    expect(highValue.transaction.flaggedReason).toContain('AMOUNT_OVER_5000');

    // 4 more normal transfers (total 5 prior transfers in last 10m), then 6th triggers velocity flag
    for (let i = 2; i <= 5; i++) {
      await executeInternalTransfer(
        {
          userId: 'u1',
          fromAccountId: 'acc1',
          toIban: bobIban,
          amountMinor: 1_000n,
          description: `Small transfer ${i}`,
          idempotencyKey: `idem-vel-${i}-0000`,
        },
        store.db,
      );
    }
    const sixth = await executeInternalTransfer(
      {
        userId: 'u1',
        fromAccountId: 'acc1',
        toIban: bobIban,
        amountMinor: 1_000n,
        description: '6th transfer in 10 minutes',
        idempotencyKey: 'idem-vel-6-0000',
      },
      store.db,
    );
    expect(sixth.transaction.status).toBe('FLAGGED');
    expect(sixth.transaction.flaggedReason).toContain('MORE_THAN_5_IN_10_MIN');
  });

  it('enforces virtual card freeze state and monthly limit during card spend', async () => {
    const store = createInMemoryBankDb();
    store.users.set('u1', {
      id: 'u1',
      email: 'a@demo.nl',
      passwordHash: 'h',
      fullName: 'A',
      role: 'CUSTOMER',
      isSystem: false,
      isFrozen: false,
      deletedAt: null,
    });
    store.accounts.set('acc1', {
      id: 'acc1',
      userId: 'u1',
      iban: generateDemoIban('NL', '0000010004'),
      currency: 'EUR',
      balanceMinor: 100_000n,
      status: 'ACTIVE',
      isPrimary: true,
    });
    store.cards.set('card1', {
      id: 'card1',
      userId: 'u1',
      accountId: 'acc1',
      isFrozen: false,
      monthlyLimitMinor: 15_000n,
      spentThisMonthMinor: 10_000n,
    });

    await expect(
      executeCardSpend(
        {
          userId: 'u1',
          cardId: 'card1',
          amountMinor: 6_000n,
          merchantName: 'Coolblue',
          idempotencyKey: 'idem-card-limit',
        },
        store.db,
      ),
    ).rejects.toMatchObject({ code: 'CARD_LIMIT_EXCEEDED' });

    store.cards.get('card1')!.isFrozen = true;
    await expect(
      executeCardSpend(
        {
          userId: 'u1',
          cardId: 'card1',
          amountMinor: 2_000n,
          merchantName: 'Coffee',
          idempotencyKey: 'idem-card-frozen',
        },
        store.db,
      ),
    ).rejects.toMatchObject({ code: 'CARD_FROZEN' });
  });

  it('credits Stripe Checkout top-ups idempotently and handles async SEPA settlement properly', async () => {
    const store = createInMemoryBankDb();
    store.users.set('u1', {
      id: 'u1',
      email: 'a@demo.nl',
      passwordHash: 'h',
      fullName: 'A',
      role: 'CUSTOMER',
      isSystem: false,
      isFrozen: false,
      deletedAt: null,
    });
    store.accounts.set('acc1', {
      id: 'acc1',
      userId: 'u1',
      iban: generateDemoIban('NL', '0000010005'),
      currency: 'EUR',
      balanceMinor: 0n,
      status: 'ACTIVE',
      isPrimary: true,
    });

    const unpaidSepaEvent = {
      id: 'evt_sepa_pending_1',
      type: 'checkout.session.completed',
      livemode: false,
      data: {
        object: {
          id: 'cs_test_sepa_1',
          payment_status: 'unpaid',
          amount_total: 25000,
          currency: 'eur',
          payment_method_types: ['sepa_debit'],
          metadata: {
            userId: 'u1',
            accountId: 'acc1',
            currency: 'EUR',
            amountMinor: '25000',
            topupIdempotencyKey: 'topup-sepa-001',
          },
        },
      },
    } as unknown as Stripe.Event;

    const pendingRes = await processVerifiedStripeEvent(unpaidSepaEvent, store.db);
    expect(pendingRes.processed).toBe(true);
    expect(store.accounts.get('acc1')?.balanceMinor).toBe(0n);

    const asyncPaidEvent = {
      id: 'evt_sepa_settled_1',
      type: 'checkout.session.async_payment_succeeded',
      livemode: false,
      data: {
        object: {
          id: 'cs_test_sepa_1',
          payment_status: 'paid',
          amount_total: 25000,
          currency: 'eur',
          payment_intent: 'pi_test_sepa_1',
          payment_method_types: ['sepa_debit'],
          metadata: {
            userId: 'u1',
            accountId: 'acc1',
            currency: 'EUR',
            amountMinor: '25000',
            topupIdempotencyKey: 'topup-sepa-001',
          },
        },
      },
    } as unknown as Stripe.Event;

    const settled = await processVerifiedStripeEvent(asyncPaidEvent, store.db);
    expect(settled.processed).toBe(true);
    expect(store.accounts.get('acc1')?.balanceMinor).toBe(25_000n);

    // Duplicate Stripe event delivery with same evt_ ID must not double-credit
    const dup = await processVerifiedStripeEvent(asyncPaidEvent, store.db);
    expect(dup.processed).toBe(false);
    expect(dup.duplicateEvent).toBe(true);
    expect(store.accounts.get('acc1')?.balanceMinor).toBe(25_000n);
  });
});
