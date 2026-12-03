import { NextRequest, NextResponse } from 'next/server';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders, getClientIp } from '@/lib/security';

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function GET(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const guard = await requireAuth(req, { require2FA: true });
  if ('error' in guard) return guard.error;
  const { auth } = guard;

  const [profile, accounts, cards, entries, logs] = await Promise.all([
    prisma.user.findUnique({
      where: { id: auth.user.id },
      select: {
        id: true,
        email: true,
        fullName: true,
        role: true,
        preferredLocale: true,
        theme: true,
        totpEnabled: true,
        isFrozen: true,
        createdAt: true,
      },
    }),
    prisma.bankAccount.findMany({
      where: { userId: auth.user.id },
      select: {
        id: true,
        iban: true,
        currency: true,
        balanceMinor: true,
        status: true,
        isPrimary: true,
        createdAt: true,
      },
    }),
    prisma.virtualCard.findMany({
      where: { userId: auth.user.id },
      select: {
        id: true,
        accountId: true,
        last4: true,
        brand: true,
        expiryMonth: true,
        expiryYear: true,
        isFrozen: true,
        monthlyLimitMinor: true,
        spentThisMonthMinor: true,
        createdAt: true,
      },
    }),
    prisma.ledgerEntry.findMany({
      where: { account: { userId: auth.user.id } },
      orderBy: { createdAt: 'desc' },
      take: 2000,
      select: {
        id: true,
        transactionId: true,
        accountId: true,
        direction: true,
        amountMinor: true,
        currency: true,
        balanceAfterMinor: true,
        createdAt: true,
      },
    }),
    prisma.auditLog.findMany({
      where: { actorUserId: auth.user.id },
      orderBy: { createdAt: 'desc' },
      take: 500,
      select: {
        id: true,
        action: true,
        entityType: true,
        entityId: true,
        createdAt: true,
      },
    }),
  ]);

  await writeAuditLog({
    actorUserId: auth.user.id,
    targetUserId: auth.user.id,
    action: 'GDPR_DATA_EXPORTED',
    entityType: 'User',
    entityId: auth.user.id,
    ipAddress: getClientIp(req),
  });

  const payload = {
    exportedAt: new Date().toISOString(),
    profile,
    accounts: accounts.map((a) => ({ ...a, balanceMinor: a.balanceMinor.toString() })),
    virtualCards: cards.map((c) => ({
      ...c,
      monthlyLimitMinor: c.monthlyLimitMinor.toString(),
      spentThisMonthMinor: c.spentThisMonthMinor.toString(),
    })),
    ledgerEntries: entries.map((e) => ({
      ...e,
      amountMinor: e.amountMinor.toString(),
      balanceAfterMinor: e.balanceAfterMinor.toString(),
    })),
    auditLogs: logs,
  };

  return new NextResponse(JSON.stringify(payload, null, 2), {
    status: 200,
    headers: {
      ...corsHeaders,
      'Content-Type': 'application/json; charset=utf-8',
      'Content-Disposition': 'attachment; filename="oistars-gdpr-export.json"',
      'Cache-Control': 'no-store',
    },
  });
}
