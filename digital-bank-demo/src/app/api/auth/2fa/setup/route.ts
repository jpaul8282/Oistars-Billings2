import { NextRequest, NextResponse } from 'next/server';
import { authenticator } from 'otplib';
import QRCode from 'qrcode';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { encryptTotpSecret } from '@/lib/crypto';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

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

  if (auth.user.totpEnabled && !auth.session.twoFactorVerified) {
    return NextResponse.json(
      { error: 'Verify your current 2FA code before rotating your authenticator secret.' },
      { status: 403, headers: corsHeaders },
    );
  }

  const secret = authenticator.generateSecret();
  const otpauthUrl = authenticator.keyuri(auth.user.email, 'Oistars Digital Bank Demo', secret);
  const qrDataUrl = await QRCode.toDataURL(otpauthUrl);
  const encryptedSecret = encryptTotpSecret(secret);

  await prisma.$transaction(async (tx) => {
    await tx.user.update({
      where: { id: auth.user.id },
      data: {
        totpPendingSecretEnc: encryptedSecret,
      },
    });
    await writeAuditLog(
      {
        actorUserId: auth.user.id,
        targetUserId: auth.user.id,
        action: 'AUTH_2FA_SETUP_INITIATED',
        entityType: 'User',
        entityId: auth.user.id,
        ipAddress: getClientIp(req),
      },
      tx,
    );
  });

  return NextResponse.json(
    {
      otpauthUrl,
      qrDataUrl,
      manualSecret: secret,
    },
    { status: 200, headers: corsHeaders },
  );
}
