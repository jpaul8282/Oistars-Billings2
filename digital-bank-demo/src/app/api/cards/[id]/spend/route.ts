import crypto from 'node:crypto';
import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { requireAuth } from '@/lib/auth';
import { executeCardSpend, LedgerError } from '@/lib/ledger';
import { parseMinorUnits } from '@/lib/money';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const cardSpendSchema = z.object({
  amountMinor: z.union([z.number().int().positive(), z.string().regex(/^\d+$/)]),
  merchantName: z.string().trim().min(2).max(100),
  idempotencyKey: z.string().trim().min(8).max(128).optional(),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function POST(req: NextRequest, context: { params: Promise<{ id: string }> }) {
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

  const parsed = cardSpendSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const idempotencyKey =
    req.headers.get('idempotency-key')?.trim() ||
    parsed.data.idempotencyKey ||
    `card-${id}-${crypto.randomUUID()}`;

  try {
    const amountMinor = parseMinorUnits(parsed.data.amountMinor);
    const result = await executeCardSpend({
      userId: auth.user.id,
      cardId: id,
      amountMinor,
      merchantName: parsed.data.merchantName,
      idempotencyKey,
      ipAddress: getClientIp(req),
    });

    return NextResponse.json(
      {
        transaction: {
          id: result.transaction.id,
          amountMinor: result.transaction.amountMinor.toString(),
          currency: result.transaction.currency,
          description: result.transaction.description,
          createdAt: result.transaction.createdAt,
        },
      },
      { status: 201, headers: corsHeaders },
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
