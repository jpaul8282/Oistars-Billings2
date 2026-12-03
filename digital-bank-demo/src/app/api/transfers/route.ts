import { NextRequest, NextResponse } from 'next/server';
import { authenticator } from 'otplib';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { decryptTotpSecret } from '@/lib/crypto';
import { executeInternalTransfer, LedgerError } from '@/lib/ledger';
import { parseMinorUnits, STEP_UP_FRESHNESS_MS, STEP_UP_THRESHOLD_MINOR } from '@/lib/money';
import { prisma } from '@/lib/prisma';
import { checkRateLimit } from '@/lib/rate-limit';
import { verifyTransferReviewToken } from '@/lib/review-token';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const executeTransferSchema = z.object({
  reviewToken: z.string().min(20),
  idempotencyKey: z.string().trim().min(8).max(128).optional(),
  totpCode: z
    .string()
    .trim()
    .regex(/^\d{6}$/, 'Enter a valid 6-digit 2FA code.')
    .optional(),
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

  const ip = getClientIp(req);
  const rl = checkRateLimit(`transfer:user:${auth.user.id}`, 15, 60 * 1000);
  if (!rl.allowed) {
    return NextResponse.json(
      { error: 'Too many transfer attempts. Please wait a moment and try again.' },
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

  const parsed = executeTransferSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const headerIdemKey = req.headers.get('idempotency-key')?.trim();
  const idempotencyKey = headerIdemKey || parsed.data.idempotencyKey;
  if (!idempotencyKey || idempotencyKey.length < 8 || idempotencyKey.length > 128) {
    return NextResponse.json(
      { error: 'An Idempotency-Key (header or body, 8–128 chars) is required.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const review = verifyTransferReviewToken(parsed.data.reviewToken, auth.user.id);
  if (!review) {
    return NextResponse.json(
      { error: 'Invalid or expired transfer review token. Please review the transfer again.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const amountMinor = parseMinorUnits(review.amountMinor);

  // Enforce step-up 2FA for transfers strictly above €500 (50,000 minor units)
  if (amountMinor > STEP_UP_THRESHOLD_MINOR) {
    const userRow = await prisma.user.findUnique({
      where: { id: auth.user.id },
      select: { totpEnabled: true, totpSecretEnc: true },
    });

    if (!userRow?.totpEnabled || !userRow.totpSecretEnc) {
      return NextResponse.json(
        {
          error: 'Two-Factor Authentication must be enabled for transfers above €500.',
          code: 'TWO_FACTOR_SETUP_REQUIRED',
        },
        { status: 403, headers: corsHeaders },
      );
    }

    const stepUpFresh =
      auth.session.lastStepUpAt !== null &&
      Date.now() - auth.session.lastStepUpAt.getTime() <= STEP_UP_FRESHNESS_MS;

    if (!stepUpFresh) {
      if (!parsed.data.totpCode) {
        return NextResponse.json(
          {
            error: 'Step-up 2FA verification code is required for transfers above €500.',
            code: 'STEP_UP_2FA_REQUIRED',
          },
          { status: 403, headers: corsHeaders },
        );
      }

      const tfaLimit = checkRateLimit(`auth:stepup:${auth.user.id}:${ip}`, 10, 5 * 60 * 1000);
      if (!tfaLimit.allowed) {
        return NextResponse.json(
          { error: 'Too many 2FA attempts. Please wait before trying again.' },
          {
            status: 429,
            headers: { ...corsHeaders, 'Retry-After': String(tfaLimit.retryAfterSeconds) },
          },
        );
      }

      const secret = decryptTotpSecret(userRow.totpSecretEnc);
      const validTotp = authenticator.verify({ token: parsed.data.totpCode, secret });
      if (!validTotp) {
        await writeAuditLog({
          actorUserId: auth.user.id,
          targetUserId: auth.user.id,
          action: 'TRANSFER_STEP_UP_FAILED',
          entityType: 'Session',
          entityId: auth.session.id,
          ipAddress: ip,
        });
        return NextResponse.json(
          { error: 'Invalid 2FA verification code.', code: 'INVALID_STEP_UP_CODE' },
          { status: 401, headers: corsHeaders },
        );
      }

      await prisma.session.update({
        where: { id: auth.session.id },
        data: { lastStepUpAt: new Date() },
      });
    }
  }

  try {
    const result = await executeInternalTransfer({
      userId: auth.user.id,
      fromAccountId: review.fromAccountId,
      toIban: review.toIban,
      amountMinor,
      description: review.description,
      idempotencyKey,
      ipAddress: ip,
    });

    return NextResponse.json(
      {
        idempotentReplay: result.idempotentReplay,
        transaction: {
          id: result.transaction.id,
          idempotencyKey: result.transaction.idempotencyKey,
          type: result.transaction.type,
          status: result.transaction.status,
          currency: result.transaction.currency,
          amountMinor: result.transaction.amountMinor.toString(),
          description: result.transaction.description,
          flaggedReason: result.transaction.flaggedReason,
          createdAt: result.transaction.createdAt,
        },
      },
      { status: result.idempotentReplay ? 200 : 201, headers: corsHeaders },
    );
  } catch (err) {
    if (err instanceof LedgerError) {
      return NextResponse.json(
        { error: err.message, code: err.code },
        { status: err.status, headers: corsHeaders },
      );
    }
    throw err;
  }
}
