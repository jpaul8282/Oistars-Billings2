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

  const q = new URL(req.url).searchParams.get('q')?.trim() ?? '';

  const users = await prisma.user.findMany({
    where: {
      isSystem: false,
      ...(q
        ? {
            OR: [
              { email: { contains: q, mode: 'insensitive' } },
              { fullName: { contains: q, mode: 'insensitive' } },
            ],
          }
        : {}),
    },
    orderBy: { createdAt: 'desc' },
    take: 100,
    select: {
      id: true,
      email: true,
      fullName: true,
      role: true,
      isFrozen: true,
      totpEnabled: true,
      failedLoginAttempts: true,
      lockedUntil: true,
      createdAt: true,
      deletedAt: true,
      accounts: {
        orderBy: { isPrimary: 'desc' },
        select: {
          id: true,
          iban: true,
          currency: true,
          balanceMinor: true,
          status: true,
          isPrimary: true,
        },
      },
    },
  });

  return NextResponse.json(
    {
      users: users.map((u) => ({
        ...u,
        accounts: u.accounts.map((a) => ({
          ...a,
          balanceMinor: a.balanceMinor.toString(),
        })),
      })),
    },
    { status: 200, headers: corsHeaders },
  );
}
