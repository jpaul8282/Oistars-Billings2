import { NextRequest, NextResponse } from 'next/server';
import { authenticator } from 'otplib';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { decryptTotpSecret } from '@/lib/crypto';
import { prisma } from '@/lib/prisma';
import { checkRateLimit } from '@/lib/rate-limit';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const verifySchema = z.object({
  code: z
    .string()
    .trim()
    .regex(/^\d{6}$/, 'Enter a valid 6-digit authenticator code.'),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function POST(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const guard = await requireAuth(req);
  if ('error' in guard) return guard.error;
  const { auth } = guard;

  const ip = getClientIp(req);
  const rl = checkRateLimit(`auth:2fa:${auth.user.id}:${ip}`, 10, 5 * 60 * 1000);
  if (!rl.allowed) {
    return NextResponse.json(
      { error: 'Too many 2FA verification attempts. Please wait before retrying.' },
      { status: 429, headers: { ...corsHeaders, 'Retry-After': String(rl.retryAfterSeconds) } },
    );
  }

  let body: unknown;
  try {
    body = await req.json();
  } catch {
    return NextResponse.json(
      { error: 'Invalid JSON payload.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const parsed = verifySchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const user = await prisma.user.findUnique({
    where: { id: auth.user.id },
    select: { id: true, totpSecretEnc: true, totpPendingSecretEnc: true, totpEnabled: true },
  });

  const activeOrPendingEnc = user?.totpPendingSecretEnc ?? user?.totpSecretEnc;
  if (!user || !activeOrPendingEnc) {
    return NextResponse.json(
      { error: '2FA has not been set up for this account.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const secret = decryptTotpSecret(activeOrPendingEnc);
  const isValid = authenticator.verify({ token: parsed.data.code, secret });

  if (!isValid) {
    await writeAuditLog({
      actorUserId: auth.user.id,
      targetUserId: auth.user.id,
      action: 'AUTH_2FA_VERIFY_FAILED',
      entityType: 'Session',
      entityId: auth.session.id,
      ipAddress: ip,
    });
    return NextResponse.json(
      { error: 'Invalid or expired authenticator code.' },
      { status: 401, headers: corsHeaders },
    );
  }

  const now = new Date();
  await prisma.$transaction(async (tx) => {
    if (user.totpPendingSecretEnc || !user.totpEnabled) {
      await tx.user.update({
        where: { id: user.id },
        data: {
          totpSecretEnc: activeOrPendingEnc,
          totpPendingSecretEnc: null,
          totpEnabled: true,
        },
      });
    }
    await tx.session.update({
      where: { id: auth.session.id },
      data: {
        twoFactorVerified: true,
        lastStepUpAt: auth.session.twoFactorVerified ? now : null,
      },
    });
    await writeAuditLog(
      {
        actorUserId: auth.user.id,
        targetUserId: auth.user.id,
        action: user.totpEnabled ? 'AUTH_2FA_VERIFIED' : 'AUTH_2FA_ENABLED',
        entityType: 'Session',
        entityId: auth.session.id,
        ipAddress: ip,
      },
      tx,
    );
  });

  return NextResponse.json(
    {
      verified: true,
      totpEnabled: true,
      lastStepUpAt: now.toISOString(),
    },
    { status: 200, headers: corsHeaders },
  );
}
