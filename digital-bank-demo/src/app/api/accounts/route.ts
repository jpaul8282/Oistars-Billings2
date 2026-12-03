import crypto from 'node:crypto';
import { Currency } from '@prisma/client';
import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { generateDemoIban } from '@/lib/iban';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const createSubAccountSchema = z.object({
  currency: z.enum(['USD', 'GBP']),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function GET(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const guard = await requireAuth(req, { require2FA: true });
  if ('error' in guard) return guard.error;
  const { auth } = guard;

  const accounts = await prisma.bankAccount.findMany({
    where: { userId: auth.user.id },
    orderBy: [{ isPrimary: 'desc' }, { createdAt: 'asc' }],
    select: {
      id: true,
      iban: true,
      currency: true,
      balanceMinor: true,
      status: true,
      isPrimary: true,
      createdAt: true,
    },
  });

  return NextResponse.json(
    {
      accounts: accounts.map((acc) => ({
        ...acc,
        balanceMinor: acc.balanceMinor.toString(),
      })),
    },
    { status: 200, headers: corsHeaders },
  );
}

export async function POST(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const guard = await requireAuth(req, { require2FA: true });
  if ('error' in guard) return guard.error;
  const { auth } = guard;

  let body: unknown;
  try {
    body = await req.json();
  } catch {
    return NextResponse.json(
      { error: 'Invalid JSON payload.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const parsed = createSubAccountSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const currency = parsed.data.currency as Currency;
  const existing = await prisma.bankAccount.findUnique({
    where: { userId_currency: { userId: auth.user.id, currency } },
    select: { id: true },
  });

  if (existing) {
    return NextResponse.json(
      { error: `You already have a ${currency} sub-account.` },
      { status: 409, headers: corsHeaders },
    );
  }

  const iban = generateDemoIban('NL');
  const cardLast4 = String(crypto.randomInt(1000, 10000));
  const expiryYear = new Date().getUTCFullYear() + 4;
  const expiryMonth = new Date().getUTCMonth() + 1;

  const created = await prisma.$transaction(async (tx) => {
    const account = await tx.bankAccount.create({
      data: {
        userId: auth.user.id,
        iban,
        currency,
        balanceMinor: 0n,
        status: 'ACTIVE',
        isPrimary: false,
      },
    });

    await tx.virtualCard.create({
      data: {
        userId: auth.user.id,
        accountId: account.id,
        last4: cardLast4,
        brand: 'VISA_DEMO',
        expiryMonth,
        expiryYear,
        isFrozen: false,
        monthlyLimitMinor: 250000n,
        spentThisMonthMinor: 0n,
      },
    });

    await writeAuditLog(
      {
        actorUserId: auth.user.id,
        targetUserId: auth.user.id,
        action: 'SUB_ACCOUNT_OPENED',
        entityType: 'BankAccount',
        entityId: account.id,
        metadata: { currency, iban },
        ipAddress: getClientIp(req),
      },
      tx,
    );

    return account;
  });

  return NextResponse.json(
    {
      account: {
        id: created.id,
        iban: created.iban,
        currency: created.currency,
        balanceMinor: created.balanceMinor.toString(),
        status: created.status,
        isPrimary: created.isPrimary,
        createdAt: created.createdAt,
      },
    },
    { status: 201, headers: corsHeaders },
  );
}
