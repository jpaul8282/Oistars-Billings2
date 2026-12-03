import { PrismaClient, Currency, TransactionStatus, TransactionType } from '@prisma/client';
import { hashPassword } from '../src/lib/crypto';
import { generateDemoIban } from '../src/lib/iban';
import { getOrCreateSystemClearingAccount, postDoubleEntryInTx } from '../src/lib/ledger';
import { writeAuditLog } from '../src/lib/audit';

const prisma = new PrismaClient();

function daysAgo(days: number, hourOffset = 10): Date {
  const d = new Date();
  d.setUTCDate(d.getUTCDate() - days);
  d.setUTCHours(hourOffset, 15, 0, 0);
  return d;
}

async function main() {
  const existingMarker = await prisma.ledgerTransaction.findUnique({
    where: { idempotencyKey: 'seed-v1-sophie-salary-m3' },
    select: { id: true },
  });

  if (existingMarker) {
    console.log('Seed data already present (seed-v1-*). Skipping duplicate seed.');
    return;
  }

  const demoPassword = process.env.SEED_DEMO_PASSWORD || 'DemoBank!2026#Pass';
  const passwordHash = await hashPassword(demoPassword);

  const sophieIban = generateDemoIban('NL', '0000001001');
  const sophieUsdIban = generateDemoIban('NL', '0000001002');
  const bramIban = generateDemoIban('NL', '0000002001');
  const lotteIban = generateDemoIban('NL', '0000003001');
  const adminIban = generateDemoIban('NL', '0000009001');

  await prisma.$transaction(async (tx) => {
    const sophie = await tx.user.upsert({
      where: { email: 'sophie.vandenberg@demo.oistars.nl' },
      update: {},
      create: {
        email: 'sophie.vandenberg@demo.oistars.nl',
        passwordHash,
        fullName: 'Sophie van den Berg',
        role: 'CUSTOMER',
        preferredLocale: 'nl',
      },
    });

    const bram = await tx.user.upsert({
      where: { email: 'bram.bakker@demo.oistars.nl' },
      update: {},
      create: {
        email: 'bram.bakker@demo.oistars.nl',
        passwordHash,
        fullName: 'Bram Bakker',
        role: 'CUSTOMER',
        preferredLocale: 'en',
      },
    });

    const lotte = await tx.user.upsert({
      where: { email: 'lotte.jansen@demo.oistars.nl' },
      update: {},
      create: {
        email: 'lotte.jansen@demo.oistars.nl',
        passwordHash,
        fullName: 'Lotte Jansen',
        role: 'CUSTOMER',
        preferredLocale: 'nl',
      },
    });

    const admin = await tx.user.upsert({
      where: { email: 'admin@demo.oistars.nl' },
      update: {},
      create: {
        email: 'admin@demo.oistars.nl',
        passwordHash,
        fullName: 'Compliance Admin',
        role: 'ADMIN',
        preferredLocale: 'en',
      },
    });

    const sophieEur = await tx.bankAccount.create({
      data: {
        userId: sophie.id,
        iban: sophieIban,
        currency: Currency.EUR,
        balanceMinor: 0n,
        isPrimary: true,
      },
    });

    const sophieUsd = await tx.bankAccount.create({
      data: {
        userId: sophie.id,
        iban: sophieUsdIban,
        currency: Currency.USD,
        balanceMinor: 0n,
        isPrimary: false,
      },
    });

    const bramEur = await tx.bankAccount.create({
      data: {
        userId: bram.id,
        iban: bramIban,
        currency: Currency.EUR,
        balanceMinor: 0n,
        isPrimary: true,
      },
    });

    const lotteEur = await tx.bankAccount.create({
      data: {
        userId: lotte.id,
        iban: lotteIban,
        currency: Currency.EUR,
        balanceMinor: 0n,
        isPrimary: true,
      },
    });

    await tx.bankAccount.create({
      data: {
        userId: admin.id,
        iban: adminIban,
        currency: Currency.EUR,
        balanceMinor: 0n,
        isPrimary: true,
      },
    });

    const expiryYear = new Date().getUTCFullYear() + 4;
    await tx.virtualCard.createMany({
      data: [
        {
          userId: sophie.id,
          accountId: sophieEur.id,
          last4: '4401',
          expiryMonth: 8,
          expiryYear,
          monthlyLimitMinor: 300_000n,
          spentThisMonthMinor: 14_550n,
        },
        {
          userId: bram.id,
          accountId: bramEur.id,
          last4: '4402',
          expiryMonth: 11,
          expiryYear,
          monthlyLimitMinor: 250_000n,
          spentThisMonthMinor: 6_200n,
        },
        {
          userId: lotte.id,
          accountId: lotteEur.id,
          last4: '4403',
          expiryMonth: 5,
          expiryYear,
          monthlyLimitMinor: 200_000n,
          spentThisMonthMinor: 4_890n,
        },
      ],
    });

    const clearingEur = await getOrCreateSystemClearingAccount(tx, Currency.EUR);
    const clearingUsd = await getOrCreateSystemClearingAccount(tx, Currency.USD);

    const schedule: Array<{
      key: string;
      days: number;
      type: TransactionType;
      status?: TransactionStatus;
      currency: Currency;
      amountMinor: bigint;
      description: string;
      fromAccountId: string;
      toAccountId: string;
      userId: string;
      allowNegativeSource?: boolean;
      flaggedReason?: string | null;
    }> = [
      // Month -3 (~85-70 days ago)
      {
        key: 'seed-v1-sophie-salary-m3',
        days: 85,
        type: 'TOP_UP',
        currency: 'EUR',
        amountMinor: 420_000n,
        description: 'Stripe iDEAL top-up — Salary Reserve',
        fromAccountId: clearingEur.id,
        toAccountId: sophieEur.id,
        userId: sophie.id,
        allowNegativeSource: true,
      },
      {
        key: 'seed-v1-bram-topup-m3',
        days: 84,
        type: 'TOP_UP',
        currency: 'EUR',
        amountMinor: 310_000n,
        description: 'Stripe Card top-up — Opening Balance',
        fromAccountId: clearingEur.id,
        toAccountId: bramEur.id,
        userId: bram.id,
        allowNegativeSource: true,
      },
      {
        key: 'seed-v1-lotte-topup-m3',
        days: 83,
        type: 'TOP_UP',
        currency: 'EUR',
        amountMinor: 280_000n,
        description: 'Stripe iDEAL top-up — Opening Balance',
        fromAccountId: clearingEur.id,
        toAccountId: lotteEur.id,
        userId: lotte.id,
        allowNegativeSource: true,
      },
      {
        key: 'seed-v1-sophie-usd-m3',
        days: 80,
        type: 'SYSTEM_SEED',
        currency: 'USD',
        amountMinor: 150_000n,
        description: 'USD Sub-account travel reserve',
        fromAccountId: clearingUsd.id,
        toAccountId: sophieUsd.id,
        userId: sophie.id,
        allowNegativeSource: true,
      },
      {
        key: 'seed-v1-sophie-to-bram-m3',
        days: 76,
        type: 'INTERNAL_TRANSFER',
        currency: 'EUR',
        amountMinor: 95_000n,
        description: 'Shared studio rent — Month 1',
        fromAccountId: sophieEur.id,
        toAccountId: bramEur.id,
        userId: sophie.id,
      },
      {
        key: 'seed-v1-bram-card-m3',
        days: 72,
        type: 'CARD_SPEND',
        currency: 'EUR',
        amountMinor: 8_450n,
        description: 'Card spend: NS Reizigers',
        fromAccountId: bramEur.id,
        toAccountId: clearingEur.id,
        userId: bram.id,
      },

      // Month -2 (~55-35 days ago)
      {
        key: 'seed-v1-sophie-salary-m2',
        days: 55,
        type: 'TOP_UP',
        currency: 'EUR',
        amountMinor: 420_000n,
        description: 'Stripe SEPA top-up — Month 2',
        fromAccountId: clearingEur.id,
        toAccountId: sophieEur.id,
        userId: sophie.id,
        allowNegativeSource: true,
      },
      {
        key: 'seed-v1-lotte-to-sophie-m2',
        days: 50,
        type: 'INTERNAL_TRANSFER',
        currency: 'EUR',
        amountMinor: 42_500n,
        description: 'Design sprint invoice #104',
        fromAccountId: lotteEur.id,
        toAccountId: sophieEur.id,
        userId: lotte.id,
      },
      {
        key: 'seed-v1-sophie-to-bram-m2',
        days: 46,
        type: 'INTERNAL_TRANSFER',
        currency: 'EUR',
        amountMinor: 95_000n,
        description: 'Shared studio rent — Month 2',
        fromAccountId: sophieEur.id,
        toAccountId: bramEur.id,
        userId: sophie.id,
      },
      {
        key: 'seed-v1-lotte-card-m2',
        days: 40,
        type: 'CARD_SPEND',
        currency: 'EUR',
        amountMinor: 12_300n,
        description: 'Card spend: Coolblue Amsterdam',
        fromAccountId: lotteEur.id,
        toAccountId: clearingEur.id,
        userId: lotte.id,
      },

      // Month -1 (~25-2 days ago)
      {
        key: 'seed-v1-sophie-topup-m1',
        days: 25,
        type: 'TOP_UP',
        currency: 'EUR',
        amountMinor: 750_000n,
        description: 'Stripe iDEAL top-up — Month 3',
        fromAccountId: clearingEur.id,
        toAccountId: sophieEur.id,
        userId: sophie.id,
        allowNegativeSource: true,
      },
      {
        key: 'seed-v1-bram-to-lotte-m1',
        days: 18,
        type: 'INTERNAL_TRANSFER',
        currency: 'EUR',
        amountMinor: 35_000n,
        description: 'Team dinner split',
        fromAccountId: bramEur.id,
        toAccountId: lotteEur.id,
        userId: bram.id,
      },
      {
        key: 'seed-v1-sophie-card-m1',
        days: 10,
        type: 'CARD_SPEND',
        currency: 'EUR',
        amountMinor: 14_550n,
        description: 'Card spend: Albert Heijn XL',
        fromAccountId: sophieEur.id,
        toAccountId: clearingEur.id,
        userId: sophie.id,
      },
      {
        key: 'seed-v1-sophie-highvalue-flag',
        days: 3,
        type: 'INTERNAL_TRANSFER',
        status: 'FLAGGED',
        currency: 'EUR',
        amountMinor: 560_000n,
        description: 'Vehicle deposit settlement (Flagged > €5,000)',
        fromAccountId: sophieEur.id,
        toAccountId: bramEur.id,
        userId: sophie.id,
        flaggedReason: 'AMOUNT_OVER_5000',
      },
    ];

    for (const item of schedule) {
      const posted = await postDoubleEntryInTx(tx, {
        idempotencyKey: item.key,
        type: item.type,
        status: item.status ?? 'POSTED',
        currency: item.currency,
        amountMinor: item.amountMinor,
        description: item.description,
        fromAccountId: item.fromAccountId,
        toAccountId: item.toAccountId,
        createdByUserId: item.userId,
        allowNegativeSource: item.allowNegativeSource,
        flaggedReason: item.flaggedReason ?? null,
      });

      const ts = daysAgo(item.days);
      await tx.ledgerTransaction.update({
        where: { id: posted.transaction.id },
        data: { createdAt: ts },
      });
      await tx.ledgerEntry.updateMany({
        where: { transactionId: posted.transaction.id },
        data: { createdAt: ts },
      });
    }

    await writeAuditLog(
      {
        actorUserId: admin.id,
        action: 'SYSTEM_DEMO_SEED_COMPLETED',
        entityType: 'System',
        metadata: {
          customers: [
            { email: sophie.email, iban: sophieIban },
            { email: bram.email, iban: bramIban },
            { email: lotte.email, iban: lotteIban },
          ],
          adminEmail: admin.email,
        },
      },
      tx,
    );
  });

  console.log('Seeded 3 demo customers + 1 admin with 3 months of double-entry transactions.');
  console.log('Sophie EUR IBAN:', sophieIban);
  console.log('Bram EUR IBAN:  ', bramIban);
  console.log('Lotte EUR IBAN: ', lotteIban);
}

main()
  .catch((err) => {
    console.error(err);
    process.exit(1);
  })
  .finally(async () => {
    await prisma.$disconnect();
  });
