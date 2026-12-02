import { NextRequest, NextResponse } from 'next/server';
import {
  getStripeClient,
  getStripeMode,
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
            'STRIPE_SECRET_KEY is not configured. Set STRIPE_SECRET_KEY in your environment secrets to enable Stripe Checkout.',
          configured: false,
        },
        { status: 503 },
      );
    }

    const body = (await request.json().catch(() => null)) as {
      items?: CheckoutCartInputItem[];
      customerEmail?: string;
    } | null;

    const items = body?.items ?? [];
    const { lines, totalCents, error } = resolveVerifiedCartLines(items);
    if (error) {
      return NextResponse.json({ error }, { status: 400 });
    }

    const origin =
      request.headers.get('origin') ||
      request.nextUrl.origin ||
      'http://localhost:3000';

    const customerEmail =
      typeof body?.customerEmail === 'string' && body.customerEmail.includes('@')
        ? body.customerEmail.trim()
        : undefined;

    const session = await stripe.checkout.sessions.create({
      mode: 'payment',
      ...(customerEmail ? { customer_email: customerEmail } : {}),
      line_items: lines.map(({ product, quantity, unitAmountCents }) => ({
        quantity,
        price_data: {
          currency: 'usd',
          unit_amount: unitAmountCents,
          product_data: {
            name: product.name,
            description: `${product.category} • ${product.unit} (${product.sku})`,
            metadata: {
              productId: product.id,
              sku: product.sku,
            },
          },
        },
      })),
      metadata: {
        source: 'bargain_chef_storefront',
        itemCount: String(lines.reduce((sum, l) => sum + l.quantity, 0)),
      },
      success_url: `${origin}/?checkout=success&session_id={CHECKOUT_SESSION_ID}`,
      cancel_url: `${origin}/?checkout=canceled`,
    });

    return NextResponse.json({
      sessionId: session.id,
      url: session.url,
      amountCents: totalCents,
      currency: 'USD',
      mode: getStripeMode(),
      status: session.status,
    });
  } catch (err) {
    console.error('[Stripe Checkout Error]', err);
    const message =
      err instanceof Error ? err.message : 'Unable to create Stripe Checkout session.';
    return NextResponse.json({ error: message }, { status: 500 });
  }
}

export async function GET(request: NextRequest) {
  try {
    const sessionId = request.nextUrl.searchParams.get('session_id');
    if (!sessionId) {
      return NextResponse.json(
        { error: 'session_id query parameter is required.' },
        { status: 400 },
      );
    }

    const stripe = getStripeClient();
    if (!stripe) {
      return NextResponse.json(
        { error: 'STRIPE_SECRET_KEY is not configured.', configured: false },
        { status: 503 },
      );
    }

    const session = await stripe.checkout.sessions.retrieve(sessionId);
    return NextResponse.json({
      sessionId: session.id,
      status: session.status,
      paymentStatus: session.payment_status,
      amountTotalCents: session.amount_total,
      currency: session.currency ? session.currency.toUpperCase() : 'USD',
      customerEmail: session.customer_details?.email || session.customer_email || null,
    });
  } catch (err) {
    console.error('[Stripe Checkout Retrieve Error]', err);
    const message =
      err instanceof Error ? err.message : 'Failed to retrieve Checkout session.';
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
