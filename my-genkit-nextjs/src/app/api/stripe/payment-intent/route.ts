import { NextRequest, NextResponse } from 'next/server';
import {
  getStripeClient,
  getStripeMode,
  isValidStripePublishableKey,
  resolveVerifiedCartLines,
  type CheckoutCartInputItem,
} from '@/lib/stripe';

export async function POST(request: NextRequest) {
  try {
    const stripe = getStripeClient();
    if (!stripe) {
      return NextResponse.json(
        {
          error:
            'STRIPE_SECRET_KEY is not configured. Set STRIPE_SECRET_KEY in your environment secrets to create PaymentIntents.',
          configured: false,
        },
        { status: 503 },
      );
    }

    const body = (await request.json().catch(() => null)) as {
      items?: CheckoutCartInputItem[];
      customerEmail?: string;
    } | null;

    const { lines, totalCents, error } = resolveVerifiedCartLines(
      body?.items ?? [],
    );
    if (error) {
      return NextResponse.json({ error }, { status: 400 });
    }

    const customerEmail =
      typeof body?.customerEmail === 'string' && body.customerEmail.includes('@')
        ? body.customerEmail.trim()
        : undefined;

    const paymentIntent = await stripe.paymentIntents.create({
      amount: totalCents,
      currency: 'usd',
      automatic_payment_methods: { enabled: true },
      ...(customerEmail ? { receipt_email: customerEmail } : {}),
      description: `Bargain Chef Grocery Order (${lines.length} product${
        lines.length === 1 ? '' : 's'
      })`,
      metadata: {
        source: 'bargain_chef_storefront',
        items: lines.map((l) => `${l.product.sku}x${l.quantity}`).join(','),
      },
    });

    const rawPubKey = process.env.NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY?.trim();
    const publishableKey = isValidStripePublishableKey(rawPubKey)
      ? rawPubKey
      : null;

    return NextResponse.json({
      id: paymentIntent.id,
      clientSecret: paymentIntent.client_secret,
      publishableKey,
      amountCents: paymentIntent.amount,
      currency: paymentIntent.currency.toUpperCase(),
      status: paymentIntent.status,
      mode: getStripeMode(),
    });
  } catch (err) {
    console.error('[Stripe PaymentIntent Error]', err);
    const message =
      err instanceof Error ? err.message : 'Unable to create Stripe PaymentIntent.';
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
