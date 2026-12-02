import { NextRequest, NextResponse } from 'next/server';
import {
  getIngCredentials,
  getIngOAuthToken,
  ingApiRequest,
  normalizeIban,
} from '@/lib/ingBank';

interface IngAccount {
  resourceId?: string;
  id?: string;
  iban?: string;
  name?: string;
  currency?: string;
}

interface IngBalanceItem {
  balanceType?: string;
  balanceAmount?: {
    amount?: string | number;
    currency?: string;
  };
}

export async function GET() {
  const creds = getIngCredentials();
  if (!creds.configured) {
    return NextResponse.json({
      configured: false,
      mode: 'unconfigured',
      iban: creds.iban,
      bic: 'INGBNL2A',
      bankName: 'ING Bank N.V.',
      bookedBalanceEur: 0,
      availableBalanceEur: 0,
      message: 'Set ING_CLIENT_ID and ING_CLIENT_SECRET in Secrets to enable live ING Bank API sync.',
    });
  }

  try {
    const accessToken = await getIngOAuthToken(creds);
    const accountsRes = await ingApiRequest<{ accounts?: IngAccount[] }>({
      method: 'GET',
      reqPath: '/v3/accounts',
      creds,
      accessToken,
    });

    const accounts = Array.isArray(accountsRes.accounts) ? accountsRes.accounts : [];
    const target = accounts.find((a) => normalizeIban(a.iban) === creds.iban) || accounts[0];
    if (!target) {
      return NextResponse.json({
        configured: true,
        mode: creds.mode,
        iban: creds.iban,
        bic: 'INGBNL2A',
        bankName: 'ING Bank N.V.',
        bookedBalanceEur: 0,
        availableBalanceEur: 0,
        accountsCount: 0,
      });
    }

    const accountId = target.resourceId || target.id || target.iban || creds.iban;
    const balancesRes = await ingApiRequest<{ balances?: IngBalanceItem[] }>({
      method: 'GET',
      reqPath: `/v3/accounts/${encodeURIComponent(accountId)}/balances`,
      creds,
      accessToken,
    });
    const balances = Array.isArray(balancesRes.balances) ? balancesRes.balances : [];
    const pick = (types: string[]) => {
      for (const t of types) {
        const hit = balances.find((b) => String(b.balanceType || '').toUpperCase() === t);
        if (hit?.balanceAmount?.amount !== undefined) {
          return Number(hit.balanceAmount.amount) || 0;
        }
      }
      return balances[0]?.balanceAmount?.amount !== undefined
        ? Number(balances[0].balanceAmount.amount) || 0
        : 0;
    };

    return NextResponse.json({
      configured: true,
      mode: creds.mode,
      accountId,
      iban: target.iban || creds.iban,
      bic: 'INGBNL2A',
      bankName: target.name || 'ING Bank N.V.',
      currency: target.currency || 'EUR',
      bookedBalanceEur: pick(['CLBD', 'PRCD']),
      availableBalanceEur: pick(['ITAV', 'XPCD', 'CLBD']),
      accountsCount: accounts.length,
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Unable to reach ING Bank API.';
    return NextResponse.json({ configured: true, error: message }, { status: 500 });
  }
}

export async function POST(req: NextRequest) {
  const creds = getIngCredentials();
  if (!creds.configured) {
    return NextResponse.json(
      { error: 'ING_CLIENT_ID and ING_CLIENT_SECRET are not configured.' },
      { status: 503 },
    );
  }

  try {
    const body = (await req.json()) as {
      amount?: number;
      currency?: string;
      creditorIban?: string;
      creditorName?: string;
      reference?: string;
    };
    const numericAmount = Number(body.amount);
    if (!Number.isFinite(numericAmount) || numericAmount <= 0) {
      return NextResponse.json({ error: 'Valid positive transfer amount is required.' }, { status: 400 });
    }

    const accessToken = await getIngOAuthToken(creds);
    const payment = await ingApiRequest<Record<string, unknown>>({
      method: 'POST',
      reqPath: '/payment-initiation/sepa-credit-transfers',
      bodyObj: {
        instructedAmount: {
          currency: (body.currency || 'EUR').toUpperCase(),
          amount: numericAmount.toFixed(2),
        },
        debtorAccount: { iban: creds.iban },
        creditorAccount: { iban: normalizeIban(body.creditorIban || creds.iban) },
        creditorName: body.creditorName || 'Jurgen Paul Westerveld',
        remittanceInformationUnstructured: (body.reference || 'Owner Draw - Oistars').slice(0, 140),
      },
      creds,
      accessToken,
    });

    return NextResponse.json({ success: true, payment }, { status: 201 });
  } catch (err) {
    const message = err instanceof Error ? err.message : 'ING Bank SEPA initiation failed.';
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
