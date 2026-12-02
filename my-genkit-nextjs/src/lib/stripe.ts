import Stripe from 'stripe';
import { STORE_PRODUCTS, type StoreProduct } from '@/lib/products';

export interface CheckoutCartInputItem {
  productId: string;
  quantity: number;
}

export interface VerifiedCartLine {
  product: StoreProduct;
  quantity: number;
  unitAmountCents: number;
  lineTotalCents: number;
}

export function isValidStripeSecretKey(key: string | undefined): key is string {
  if (!key) return false;
  const trimmed = key.trim();
  return (
    (trimmed.startsWith('sk_') || trimmed.startsWith('rk_')) &&
    !trimmed.includes('PLACEHOLDER')
  );
}

export function isValidStripePublishableKey(key: string | undefined): boolean {
  if (!key) return false;
  const trimmed = key.trim();
  return trimmed.startsWith('pk_') && !trimmed.includes('PLACEHOLDER');
}

export function getStripeMode(): 'live' | 'test' | 'unconfigured' {
  const key = process.env.STRIPE_SECRET_KEY;
  if (!isValidStripeSecretKey(key)) return 'unconfigured';
  return key.trim().startsWith('sk_live_') || key.trim().startsWith('rk_live_')
    ? 'live'
    : 'test';
}

export function getStripeClient(): Stripe | null {
  const key = process.env.STRIPE_SECRET_KEY;
  if (!isValidStripeSecretKey(key)) return null;
  return new Stripe(key.trim(), {
    appInfo: {
      name: 'BargainChefStorefront',
      version: '1.0.0',
    },
  });
}

/**
 * Resolves client-submitted product IDs and quantities against the authoritative
 * server-side STORE_PRODUCTS catalog to prevent client-side price tampering.
 */
export function resolveVerifiedCartLines(
  items: CheckoutCartInputItem[],
): { lines: VerifiedCartLine[]; totalCents: number; error?: string } {
  if (!Array.isArray(items) || items.length === 0) {
    return { lines: [], totalCents: 0, error: 'Cart must contain at least one item.' };
  }

  const aggregated = new Map<string, number>();
  for (const item of items) {
    if (!item || typeof item.productId !== 'string') continue;
    const qty = Math.floor(Number(item.quantity));
    if (!Number.isFinite(qty) || qty <= 0 || qty > 99) {
      return {
        lines: [],
        totalCents: 0,
        error: `Invalid quantity for product "${item.productId}".`,
      };
    }
    aggregated.set(item.productId, (aggregated.get(item.productId) || 0) + qty);
  }

  const lines: VerifiedCartLine[] = [];
  let totalCents = 0;

  for (const [productId, quantity] of aggregated.entries()) {
    const product = STORE_PRODUCTS.find((p) => p.id === productId);
    if (!product) {
      return {
        lines: [],
        totalCents: 0,
        error: `Unknown store product: "${productId}".`,
      };
    }
    if (!product.inStock) {
      return {
        lines: [],
        totalCents: 0,
        error: `Product "${product.name}" is currently out of stock.`,
      };
    }
    const unitAmountCents = Math.round(product.unitPrice * 100);
    const lineTotalCents = unitAmountCents * quantity;
    lines.push({ product, quantity, unitAmountCents, lineTotalCents });
    totalCents += lineTotalCents;
  }

  if (lines.length === 0 || totalCents <= 0) {
    return { lines: [], totalCents: 0, error: 'Cart total must be greater than zero.' };
  }

  return { lines, totalCents };
}
