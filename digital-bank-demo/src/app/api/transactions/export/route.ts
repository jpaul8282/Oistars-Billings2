import { NextRequest, NextResponse } from 'next/server';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { buildCsvDocument } from '@/lib/csv';
import { buildCorsHeaders, getClientIp } from '@/lib/security';
import { queryUserTransactions, transactionFilterSchema } from '@/lib/transactions-query';

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function GET(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const guard = await requireAuth(req, { require2FA: true });
  if ('error' in guard) return guard.error;
  const { auth } = guard;

  const url = new URL(req.url);
  const rawParams = Object.fromEntries(url.searchParams.entries());
  const parsed = transactionFilterSchema.safeParse(rawParams);

  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Invalid export filters.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const data = await queryUserTransactions(auth.user.id, parsed.data, { overrideLimit: 5000 });

  const csv = buildCsvDocument(
    [
      'Transaction ID',
      'Date (UTC)',
      'Type',
      'Direction',
      'Status',
      'Currency',
      'Amount (Minor Units)',
      'Amount (Decimal)',
      'Counterparty',
      'Counterparty IBAN',
      'Description',
    ],
    data.items.map((item) => {
      const minor = BigInt(item.amountMinor);
      const decimal = `${(minor / 100n).toString()}.${(minor % 100n).toString().padStart(2, '0')}`;
      return [
        item.id,
        item.createdAt,
        item.type,
        item.direction,
        item.status,
        item.currency,
        item.amountMinor,
        item.direction === 'DEBIT' ? `-${decimal}` : decimal,
        item.counterpartyName,
        item.counterpartyIban ?? '',
        item.description,
      ];
    }),
  );

  await writeAuditLog({
    actorUserId: auth.user.id,
    targetUserId: auth.user.id,
    action: 'TRANSACTIONS_CSV_EXPORTED',
    entityType: 'LedgerTransaction',
    metadata: { rowCount: data.items.length },
    ipAddress: getClientIp(req),
  });

  return new NextResponse(csv, {
    status: 200,
    headers: {
      ...corsHeaders,
      'Content-Type': 'text/csv; charset=utf-8',
      'Content-Disposition': 'attachment; filename="oistars-bank-transactions.csv"',
      'Cache-Control': 'no-store',
    },
  });
}
