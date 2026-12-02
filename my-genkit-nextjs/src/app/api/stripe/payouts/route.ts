import { NextRequest, NextResponse } from 'next/server';
import type Stripe from 'stripe';
import { getStripeClient, getStripeMode } from '@/lib/stripe';

function getConnectAccountId(req?: NextRequest): string | undefined {
  const fromHeader = req?.headers.get('x-stripe-account')?.trim();
  const fromEnv = process.env.STRIPE_CONNECT_ACCOUNT_ID?.trim();
  const candidate = fromHeader || fromEnv || '';
  if (!candidate || candidate.includes('PLACEHOLDER') || !candidate.startsWith('acct_')) {
    return undefined;
  }
  return candidate;
}

export async function GET(req: NextRequest) {
  const stripe = getStripeClient();
  const mode = getStripeMode();
  const connectAccountId = getConnectAccountId(req);

  if (!stripe) {
    return NextResponse.json({
      configured: false,
      mode: 'unconfigured',
      availableEur: 0,
      pendingEur: 0,
      payouts: [],
      externalBanks: [],
      message: 'Configure STRIPE_SECRET_KEY in Secrets to enable live Stripe payouts.',
    });
  }

  try {
    const requestOptions: Stripe.RequestOptions | undefined = connectAccountId
      ? { stripeAccount: connectAccountId }
      : undefined;

    const [balance, payoutList, account] = await Promise.all([
      stripe.balance.retrieve(requestOptions),
      stripe.payouts.list({ limit: 20 }, requestOptions),
      (connectAccountId
        ? stripe.accounts.retrieve(connectAccountId)
        : stripe.accounts.retrieve()
      ).catch(() => null),
    ]);

    const findEur = (entries: Stripe.Balance.Available[] | Stripe.Balance.Pending[]) => {
      const eur = entries.find((b) => b.currency.toLowerCase() === 'eur') || entries[0];
      return eur ? Math.round(eur.amount) / 100 : 0;
    };

    const rawExternal = account?.external_accounts?.data || [];
    const externalBanks = rawExternal
      .filter((item): item is Stripe.BankAccount => item.object === 'bank_account')
      .map((bank) => ({
        id: bank.id,
        bankName: bank.bank_name || 'ING Bank N.V.',
        last4: bank.last4 || '2146',
        currency: (bank.currency || 'eur').toUpperCase(),
        defaultForCurrency: Boolean(bank.default_for_currency),
        status: bank.status || 'verified',
      }));

    return NextResponse.json({
      configured: true,
      mode,
      accountId: account?.id || connectAccountId || null,
      payoutsEnabled: Boolean(account?.payouts_enabled ?? true),
      availableEur: findEur(balance.available),
      pendingEur: findEur(balance.pending),
      externalBanks,
      payouts: payoutList.data.map((po) => ({
        id: po.id,
        amount: Math.round(po.amount) / 100,
        currency: po.currency.toUpperCase(),
        status: po.status,
        method: po.method,
        arrivalDate: po.arrival_date * 1000,
        createdAt: po.created * 1000,
        balanceTransactionId:
          typeof po.balance_transaction === 'string'
            ? po.balance_transaction
            : po.balance_transaction?.id || null,
        description: po.description || 'Stripe Live Payout',
      })),
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Unable to query Stripe payouts.';
    return NextResponse.json({ error: message }, { status: 500 });
  }
}

export async function POST(req: NextRequest) {
  const stripe = getStripeClient();
  if (!stripe) {
    return NextResponse.json(
      { error: 'Stripe is not configured. Add STRIPE_SECRET_KEY in your environment Secrets.' },
      { status: 503 },
    );
  }

  try {
    const body = (await req.json()) as {
      amount?: number;
      currency?: string;
      method?: 'instant' | 'standard';
      destinationBankAccountId?: string;
      description?: string;
      userId?: string;
    };

    const numericAmount = Number(body.amount);
    const amountCents = Math.round(numericAmount * 100);
    if (!Number.isFinite(numericAmount) || amountCents <= 0) {
      return NextResponse.json({ error: 'Valid positive payout amount is required.' }, { status: 400 });
    }

    const connectAccountId = getConnectAccountId(req);
    const requestOptions: Stripe.RequestOptions | undefined = connectAccountId
      ? { stripeAccount: connectAccountId }
      : undefined;

    const params: Stripe.PayoutCreateParams = {
      amount: amountCents,
      currency: (body.currency || 'eur').toLowerCase(),
      method: body.method === 'standard' ? 'standard' : 'instant',
      description: body.description || 'Oistars Owner Draw - Live Stripe Payout',
      statement_descriptor: 'OISTARS PAYOUT',
      metadata: {
        userId: body.userId || 'jurgen-westerveld',
        destinationBank: 'ING Bank N.V.',
        destinationIban: 'NL43INGB0006372146',
      },
    };

    const destId = (body.destinationBankAccountId || '').trim();
    if (destId.startsWith('ba_') || destId.startsWith('card_')) {
      params.destination = destId;
    }

    const payout = await stripe.payouts.create(params, requestOptions);
    return NextResponse.json(
      {
        success: true,
        payout: {
          id: payout.id,
          amount: Math.round(payout.amount) / 100,
          currency: payout.currency.toUpperCase(),
          status: payout.status,
          method: payout.method,
          arrivalDate: payout.arrival_date * 1000,
          balanceTransactionId:
            typeof payout.balance_transaction === 'string'
              ? payout.balance_transaction
              : payout.balance_transaction?.id || null,
        },
      },
      { status: 201 },
    );
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Unable to create Stripe payout.';
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
