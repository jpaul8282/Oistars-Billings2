import { NextRequest, NextResponse } from 'next/server';
import { requireAuth } from '@/lib/auth';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders } from '@/lib/security';

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function GET(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const guard = await requireAuth(req, { require2FA: true });
  if ('error' in guard) return guard.error;
  const { auth } = guard;

  const cards = await prisma.virtualCard.findMany({
    where: { userId: auth.user.id },
    orderBy: { createdAt: 'asc' },
    include: {
      account: {
        select: { id: true, iban: true, currency: true, status: true },
      },
    },
  });

  return NextResponse.json(
    {
      cards: cards.map((card) => ({
        id: card.id,
        accountId: card.accountId,
        last4: card.last4,
        brand: card.brand,
        expiryMonth: card.expiryMonth,
        expiryYear: card.expiryYear,
        isFrozen: card.isFrozen,
        monthlyLimitMinor: card.monthlyLimitMinor.toString(),
        spentThisMonthMinor: card.spentThisMonthMinor.toString(),
        account: card.account,
      })),
    },
    { status: 200, headers: corsHeaders },
  );
}
