import crypto from 'node:crypto';
import type { Currency } from '@prisma/client';
import { getSessionSecret } from './env';

export interface TransferReviewPayload {
  userId: string;
  fromAccountId: string;
  toAccountId: string;
  toIban: string;
  currency: Currency;
  amountMinor: string;
  description: string;
  exp: number;
}

const REVIEW_TOKEN_TTL_MS = 5 * 60 * 1000;

function signPayload(encodedPayload: string): string {
  return crypto
    .createHmac('sha256', getSessionSecret())
    .update(`transfer-review:${encodedPayload}`, 'utf8')
    .digest('base64url');
}

export function createTransferReviewToken(data: Omit<TransferReviewPayload, 'exp'>): {
  reviewToken: string;
  expiresAt: string;
} {
  const exp = Date.now() + REVIEW_TOKEN_TTL_MS;
  const payload: TransferReviewPayload = { ...data, exp };
  const encoded = Buffer.from(JSON.stringify(payload), 'utf8').toString('base64url');
  const signature = signPayload(encoded);
  return {
    reviewToken: `${encoded}.${signature}`,
    expiresAt: new Date(exp).toISOString(),
  };
}

export function verifyTransferReviewToken(
  token: string,
  expectedUserId: string,
): TransferReviewPayload | null {
  const parts = token.split('.');
  if (parts.length !== 2) return null;
  const [encoded, providedSig] = parts as [string, string];

  const expectedSig = signPayload(encoded);
  const a = Buffer.from(providedSig, 'utf8');
  const b = Buffer.from(expectedSig, 'utf8');
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
    return null;
  }

  try {
    const parsed = JSON.parse(
      Buffer.from(encoded, 'base64url').toString('utf8'),
    ) as TransferReviewPayload;
    if (
      !parsed ||
      parsed.userId !== expectedUserId ||
      typeof parsed.exp !== 'number' ||
      parsed.exp < Date.now() ||
      typeof parsed.fromAccountId !== 'string' ||
      typeof parsed.toAccountId !== 'string' ||
      typeof parsed.toIban !== 'string' ||
      typeof parsed.amountMinor !== 'string' ||
      typeof parsed.description !== 'string'
    ) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}
