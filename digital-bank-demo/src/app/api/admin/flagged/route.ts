import { NextRequest, NextResponse } from 'next/server';
import { requireAuth } from '@/lib/auth';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders } from '@/lib/security';

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function GET(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const guard = await requireAuth(req, { requireAdmin: true, require2FA: true });
  if ('error' in guard) return guard.error;

  const flagged = await prisma.ledgerTransaction.findMany({
    where: {
      OR: [{ status: 'FLAGGED' }, { flaggedReason: { not: null } }],
    },
    orderBy: { createdAt: 'desc' },
    take: 100,
    include: {
      fromAccount: {
        select: {
          iban: true,
          user: { select: { id: true, fullName: true, email: true, isFrozen: true } },
        },
      },
      toAccount: {
        select: {
          iban: true,
          user: { select: { id: true, fullName: true, email: true } },
        },
      },
    },
  });

  return NextResponse.json(
    {
      transactions: flagged.map((tx) => ({
        id: tx.id,
        type: tx.type,
        status: tx.status,
        currency: tx.currency,
        amountMinor: tx.amountMinor.toString(),
        description: tx.description,
        flaggedReason: tx.flaggedReason,
        createdAt: tx.createdAt.toISOString(),
        from: tx.fromAccount
          ? {
              iban: tx.fromAccount.iban,
              userId: tx.fromAccount.user.id,
              fullName: tx.fromAccount.user.fullName,
              email: tx.fromAccount.user.email,
              isFrozen: tx.fromAccount.user.isFrozen,
            }
          : null,
        to: tx.toAccount
          ? {
              iban: tx.toAccount.iban,
              userId: tx.toAccount.user.id,
              fullName: tx.toAccount.user.fullName,
              email: tx.toAccount.user.email,
            }
          : null,
      })),
    },
    { status: 200, headers: corsHeaders },
  );
}
