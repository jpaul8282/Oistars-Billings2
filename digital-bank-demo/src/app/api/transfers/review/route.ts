import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { requireAuth } from '@/lib/auth';
import { formatIban, isValidIban, normalizeIban } from '@/lib/iban';
import {
  HIGH_VALUE_FLAG_THRESHOLD_MINOR,
  parseMinorUnits,
  STEP_UP_THRESHOLD_MINOR,
} from '@/lib/money';
import { prisma } from '@/lib/prisma';
import { createTransferReviewToken } from '@/lib/review-token';
import { buildCorsHeaders, verifyCsrfAndOrigin } from '@/lib/security';

const reviewSchema = z.object({
  fromAccountId: z.string().min(1),
  toIban: z.string().trim().min(15).max(40),
  amountMinor: z.union([z.number().int().positive(), z.string().regex(/^\d+$/)]),
  description: z.string().trim().min(1).max(140),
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

  const parsed = reviewSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  let amountMinor: bigint;
  try {
    amountMinor = parseMinorUnits(parsed.data.amountMinor);
  } catch (err) {
    return NextResponse.json(
      { error: err instanceof Error ? err.message : 'Invalid amount.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const normalizedToIban = normalizeIban(parsed.data.toIban);
  if (!isValidIban(normalizedToIban)) {
    return NextResponse.json(
      { error: 'Invalid IBAN checksum. Please verify the recipient IBAN.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const fromAccount = await prisma.bankAccount.findUnique({
    where: { id: parsed.data.fromAccountId },
  });

  if (!fromAccount || fromAccount.userId !== auth.user.id) {
    return NextResponse.json(
      { error: 'Source account not found for your profile.' },
      { status: 404, headers: corsHeaders },
    );
  }

  if (fromAccount.status === 'FROZEN') {
    return NextResponse.json(
      { error: 'Your source account is currently frozen.' },
      { status: 403, headers: corsHeaders },
    );
  }

  const toAccount = await prisma.bankAccount.findUnique({
    where: { iban: normalizedToIban },
    include: {
      user: {
        select: { id: true, fullName: true, isSystem: true, isFrozen: true, deletedAt: true },
      },
    },
  });

  if (!toAccount || toAccount.user.isSystem || toAccount.user.deletedAt) {
    return NextResponse.json(
      { error: 'No internal customer account matches that IBAN.' },
      { status: 404, headers: corsHeaders },
    );
  }

  if (toAccount.id === fromAccount.id) {
    return NextResponse.json(
      { error: 'Source and destination accounts cannot be the same.' },
      { status: 400, headers: corsHeaders },
    );
  }

  if (toAccount.status === 'FROZEN' || toAccount.user.isFrozen) {
    return NextResponse.json(
      { error: 'Recipient account is frozen and cannot accept transfers.' },
      { status: 403, headers: corsHeaders },
    );
  }

  if (fromAccount.currency !== toAccount.currency) {
    return NextResponse.json(
      {
        error: `Currency mismatch: your account is ${fromAccount.currency}, destination account is ${toAccount.currency}.`,
      },
      { status: 400, headers: corsHeaders },
    );
  }

  if (fromAccount.balanceMinor < amountMinor) {
    return NextResponse.json(
      { error: 'Insufficient balance for this transfer.' },
      { status: 422, headers: corsHeaders },
    );
  }

  const requiresStepUp2FA = amountMinor > STEP_UP_THRESHOLD_MINOR;
  const requires2FASetup = requiresStepUp2FA && !auth.user.totpEnabled;

  const { reviewToken, expiresAt } = createTransferReviewToken({
    userId: auth.user.id,
    fromAccountId: fromAccount.id,
    toAccountId: toAccount.id,
    toIban: normalizedToIban,
    currency: fromAccount.currency,
    amountMinor: amountMinor.toString(),
    description: parsed.data.description.trim(),
  });

  return NextResponse.json(
    {
      review: {
        reviewToken,
        expiresAt,
        fromAccount: {
          id: fromAccount.id,
          iban: fromAccount.iban,
          formattedIban: formatIban(fromAccount.iban),
          currency: fromAccount.currency,
          balanceAfterMinor: (fromAccount.balanceMinor - amountMinor).toString(),
        },
        toAccount: {
          id: toAccount.id,
          iban: normalizedToIban,
          formattedIban: formatIban(normalizedToIban),
          recipientName: toAccount.user.fullName,
          currency: toAccount.currency,
        },
        amountMinor: amountMinor.toString(),
        currency: fromAccount.currency,
        description: parsed.data.description.trim(),
        requiresStepUp2FA,
        requires2FASetup,
        willFlagHighValue: amountMinor > HIGH_VALUE_FLAG_THRESHOLD_MINOR,
      },
    },
    { status: 200, headers: corsHeaders },
  );
}
