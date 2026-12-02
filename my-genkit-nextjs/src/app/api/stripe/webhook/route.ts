import { NextRequest, NextResponse } from 'next/server';
import type Stripe from 'stripe';
import { getStripeClient } from '@/lib/stripe';

export async function POST(request: NextRequest) {
  const stripe = getStripeClient();
  if (!stripe) {
    return NextResponse.json(
      { error: 'STRIPE_SECRET_KEY is not configured.' },
      { status: 503 },
    );
  }

  const webhookSecret = process.env.STRIPE_WEBHOOK_SECRET?.trim();
  const signature = request.headers.get('stripe-signature');
  const rawBody = await request.text();

  let event: Stripe.Event;
  try {
    if (webhookSecret) {
      if (!signature) {
        return NextResponse.json(
          { error: 'Missing stripe-signature header.' },
          { status: 400 },
        );
      }
      event = stripe.webhooks.constructEvent(rawBody, signature, webhookSecret);
    } else {
      event = JSON.parse(rawBody) as Stripe.Event;
    }
  } catch (err) {
    const message =
      err instanceof Error ? err.message : 'Invalid Stripe webhook payload.';
    return NextResponse.json({ error: message }, { status: 400 });
  }

  switch (event.type) {
    case 'checkout.session.completed': {
      const session = event.data.object as Stripe.Checkout.Session;
      console.log(
        `[Stripe Webhook] Checkout completed: ${session.id} (${session.payment_status})`,
      );
      break;
    }
    case 'payment_intent.succeeded': {
      const pi = event.data.object as Stripe.PaymentIntent;
      console.log(
        `[Stripe Webhook] PaymentIntent succeeded: ${pi.id} (${pi.amount} ${pi.currency})`,
      );
      break;
    }
    case 'payment_intent.payment_failed': {
      const pi = event.data.object as Stripe.PaymentIntent;
      console.warn(
        `[Stripe Webhook] PaymentIntent failed: ${pi.id} - ${pi.last_payment_error?.message || 'unknown'}`,
      );
      break;
    }
    default:
      break;
  }

  return NextResponse.json({ received: true, type: event.type });
}
