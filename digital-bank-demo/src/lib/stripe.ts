import Stripe from 'stripe';

const globalForStripe = globalThis as unknown as {
  __stripeClient?: Stripe;
};

export function getStripeSecretKey(): string {
  const key = process.env.STRIPE_SECRET_KEY?.trim();
  if (!key) {
    throw new Error('STRIPE_SECRET_KEY is not configured.');
  }
  if (!key.startsWith('sk_test_') && !key.startsWith('rk_test_')) {
    throw new Error(
      'Demo safety check: only Stripe TEST MODE secret keys (sk_test_... or rk_test_...) are allowed.',
    );
  }
  return key;
}

export function getStripeWebhookSecret(): string {
  const secret = process.env.STRIPE_WEBHOOK_SECRET?.trim();
  if (!secret) {
    throw new Error('STRIPE_WEBHOOK_SECRET is not configured.');
  }
  return secret;
}

export function isStripeConfigured(): boolean {
  const key = process.env.STRIPE_SECRET_KEY?.trim();
  return Boolean(key && (key.startsWith('sk_test_') || key.startsWith('rk_test_')));
}

export function getStripeClient(): Stripe {
  const secretKey = getStripeSecretKey();
  if (!globalForStripe.__stripeClient) {
    globalForStripe.__stripeClient = new Stripe(secretKey, {
      typescript: true,
    });
  }
  return globalForStripe.__stripeClient;
}
