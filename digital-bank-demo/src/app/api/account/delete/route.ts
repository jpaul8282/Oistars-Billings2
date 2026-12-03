import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { clearSessionCookie, requireAuth } from '@/lib/auth';
import { verifyPassword } from '@/lib/crypto';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const deleteSchema = z.object({
  password: z.string().min(1),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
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

  const parsed = deleteSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Current password confirmation is required.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const user = await prisma.user.findUnique({
    where: { id: auth.user.id },
    include: { accounts: { select: { id: true, balanceMinor: true, currency: true } } },
  });

  if (!user) {
    return NextResponse.json(
      { error: 'Account not found.' },
      { status: 404, headers: corsHeaders },
    );
  }

  const valid = await verifyPassword(user.passwordHash, parsed.data.password);
  if (!valid) {
    return NextResponse.json(
      { error: 'Invalid password confirmation.' },
      { status: 401, headers: corsHeaders },
    );
  }

  const nonZero = user.accounts.find((a) => a.balanceMinor !== 0n);
  if (nonZero) {
    return NextResponse.json(
      {
        error: `Please transfer or clear remaining ${nonZero.currency} balance before closing your account (ledger retention applies).`,
      },
      { status: 409, headers: corsHeaders },
    );
  }

  const now = new Date();
  await prisma.$transaction(async (tx) => {
    await tx.user.update({
      where: { id: user.id },
      data: {
        email: `deleted-${user.id}@anonymized.local`,
        fullName: 'Deleted Customer',
        passwordHash: 'DELETED_ACCOUNT',
        totpSecretEnc: null,
        totpPendingSecretEnc: null,
        totpEnabled: false,
        isFrozen: true,
        deletedAt: now,
      },
    });
    await tx.bankAccount.updateMany({
      where: { userId: user.id },
      data: { status: 'FROZEN' },
    });
    await tx.virtualCard.updateMany({
      where: { userId: user.id },
      data: { isFrozen: true },
    });
    await tx.session.deleteMany({
      where: { userId: user.id },
    });
    await writeAuditLog(
      {
        actorUserId: user.id,
        targetUserId: user.id,
        action: 'GDPR_ACCOUNT_ANONYMIZED',
        entityType: 'User',
        entityId: user.id,
        metadata: { retainedImmutableLedger: true },
        ipAddress: getClientIp(req),
      },
      tx,
    );
  });

  const response = NextResponse.json({ deleted: true }, { status: 200, headers: corsHeaders });
  clearSessionCookie(response);
  return response;
}
