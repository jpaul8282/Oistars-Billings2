import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { parseMinorUnits } from '@/lib/money';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const MAX_MONTHLY_LIMIT_MINOR = 10_000_000n; // €100,000.00 max demo cap

const updateCardSchema = z
  .object({
    isFrozen: z.boolean().optional(),
    monthlyLimitMinor: z
      .union([z.number().int().nonnegative(), z.string().regex(/^\d+$/)])
      .optional(),
  })
  .refine((data) => data.isFrozen !== undefined || data.monthlyLimitMinor !== undefined, {
    message: 'Provide isFrozen and/or monthlyLimitMinor to update.',
  });

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function PATCH(req: NextRequest, context: { params: Promise<{ id: string }> }) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const guard = await requireAuth(req, { require2FA: true });
  if ('error' in guard) return guard.error;
  const { auth } = guard;
  const { id } = await context.params;

  let body: unknown;
  try {
    body = await req.json();
  } catch {
    return NextResponse.json(
      { error: 'Invalid JSON payload.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const parsed = updateCardSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const existing = await prisma.virtualCard.findUnique({
    where: { id },
  });

  if (!existing || existing.userId !== auth.user.id) {
    return NextResponse.json(
      { error: 'Virtual card not found.' },
      { status: 404, headers: corsHeaders },
    );
  }

  let newLimitMinor: bigint | undefined;
  if (parsed.data.monthlyLimitMinor !== undefined) {
    try {
      newLimitMinor = parseMinorUnits(parsed.data.monthlyLimitMinor, { allowZero: true });
    } catch (err) {
      return NextResponse.json(
        { error: err instanceof Error ? err.message : 'Invalid monthly limit.' },
        { status: 400, headers: corsHeaders },
      );
    }
    if (newLimitMinor > MAX_MONTHLY_LIMIT_MINOR) {
      return NextResponse.json(
        { error: 'Monthly limit cannot exceed 100,000.00 in demo mode.' },
        { status: 400, headers: corsHeaders },
      );
    }
  }

  const updated = await prisma.$transaction(async (tx) => {
    const card = await tx.virtualCard.update({
      where: { id: existing.id },
      data: {
        isFrozen: parsed.data.isFrozen ?? existing.isFrozen,
        monthlyLimitMinor: newLimitMinor ?? existing.monthlyLimitMinor,
      },
      include: {
        account: { select: { id: true, iban: true, currency: true, status: true } },
      },
    });

    await writeAuditLog(
      {
        actorUserId: auth.user.id,
        targetUserId: auth.user.id,
        action: 'VIRTUAL_CARD_UPDATED',
        entityType: 'VirtualCard',
        entityId: card.id,
        metadata: {
          isFrozen: card.isFrozen,
          monthlyLimitMinor: card.monthlyLimitMinor.toString(),
        },
        ipAddress: getClientIp(req),
      },
      tx,
    );

    return card;
  });

  return NextResponse.json(
    {
      card: {
        id: updated.id,
        accountId: updated.accountId,
        last4: updated.last4,
        brand: updated.brand,
        expiryMonth: updated.expiryMonth,
        expiryYear: updated.expiryYear,
        isFrozen: updated.isFrozen,
        monthlyLimitMinor: updated.monthlyLimitMinor.toString(),
        spentThisMonthMinor: updated.spentThisMonthMinor.toString(),
        account: updated.account,
      },
    },
    { status: 200, headers: corsHeaders },
  );
}
