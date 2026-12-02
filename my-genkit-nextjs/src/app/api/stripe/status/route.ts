import { NextRequest, NextResponse } from 'next/server';
import {
  getStripeClient,
  getStripeMode,
  isValidStripePublishableKey,
} from '@/lib/stripe';

export async function GET(request: NextRequest) {
  const mode = getStripeMode();
  const rawPubKey = process.env.NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY?.trim();
  const publishableKeyConfigured = isValidStripePublishableKey(rawPubKey);
  const publishableKey = publishableKeyConfigured ? rawPubKey : null;
  const publishableKeyMode: 'live' | 'test' | 'unconfigured' = !publishableKey
    ? 'unconfigured'
    : publishableKey.startsWith('pk_live_')
      ? 'live'
      : 'test';
  const stripe = getStripeClient();

  if (!stripe) {
    return NextResponse.json({
      configured: false,
      mode,
      publishableKeyConfigured,
      publishableKey,
      publishableKeyMode,
      message:
        'STRIPE_SECRET_KEY is not configured. Add it to your environment secrets to enable live Stripe checkout.',
    });
  }

  const verify = request.nextUrl.searchParams.get('verify') === '1';
  if (!verify) {
    return NextResponse.json({
      configured: true,
      mode,
      publishableKeyConfigured,
      publishableKey,
      publishableKeyMode,
    });
  }

  try {
    const balance = await stripe.balance.retrieve();
    return NextResponse.json({
      configured: true,
      mode,
      publishableKeyConfigured,
      publishableKey,
      publishableKeyMode,
      verified: true,
      availableCurrencies: balance.available.map((b) => b.currency.toUpperCase()),
    });
  } catch (err) {
    const message =
      err instanceof Error ? err.message : 'Failed to verify Stripe API key';
    return NextResponse.json(
      {
        configured: true,
        mode,
        publishableKeyConfigured,
        publishableKey,
        publishableKeyMode,
        verified: false,
        error: message,
      },
      { status: 502 },
    );
  }
}
