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

  const sessionId = new URL(req.url).searchParams.get('sessionId')?.trim();
  if (!sessionId) {
    return NextResponse.json(
      { error: 'sessionId query parameter is required.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const tx = await prisma.ledgerTransaction.findFirst({
    where: {
      stripeSessionId: sessionId,
      createdByUserId: auth.user.id,
    },
    select: {
      id: true,
      status: true,
      currency: true,
      amountMinor: true,
      createdAt: true,
    },
  });

  if (!tx) {
    return NextResponse.json({ settled: false }, { status: 200, headers: corsHeaders });
  }

  return NextResponse.json(
    {
      settled: true,
      transaction: {
        ...tx,
        amountMinor: tx.amountMinor.toString(),
      },
    },
    { status: 200, headers: corsHeaders },
  );
}
