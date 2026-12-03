import crypto from 'node:crypto';
import { z } from 'zod';

const envSchema = z.object({
  NODE_ENV: z.enum(['development', 'test', 'production']).default('development'),
  DATABASE_URL: z.string().min(1).optional(),
  SESSION_SECRET: z.string().min(32).optional(),
  TOTP_ENCRYPTION_KEY: z.string().min(32).optional(),
  APP_ORIGIN: z.string().url().default('http://localhost:3000'),
  STRIPE_SECRET_KEY: z.string().optional(),
  NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY: z.string().optional(),
  STRIPE_WEBHOOK_SECRET: z.string().optional(),
});

const parsed = envSchema.parse({
  NODE_ENV: process.env.NODE_ENV,
  DATABASE_URL: process.env.DATABASE_URL,
  SESSION_SECRET: process.env.SESSION_SECRET,
  TOTP_ENCRYPTION_KEY: process.env.TOTP_ENCRYPTION_KEY,
  APP_ORIGIN: process.env.APP_ORIGIN || 'http://localhost:3000',
  STRIPE_SECRET_KEY: process.env.STRIPE_SECRET_KEY,
  NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY: process.env.NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY,
  STRIPE_WEBHOOK_SECRET: process.env.STRIPE_WEBHOOK_SECRET,
});

// Ephemeral in-memory fallback keys for local/test runs when env secrets are omitted.
// In production, both secrets MUST be set via environment variables.
const globalForSecrets = globalThis as unknown as {
  __ephemeralSessionSecret?: string;
  __ephemeralTotpKey?: Buffer;
};

export function getSessionSecret(): string {
  if (parsed.SESSION_SECRET) return parsed.SESSION_SECRET;
  if (parsed.NODE_ENV === 'production') {
    throw new Error('SESSION_SECRET environment variable must be set in production.');
  }
  if (!globalForSecrets.__ephemeralSessionSecret) {
    globalForSecrets.__ephemeralSessionSecret = crypto.randomBytes(32).toString('hex');
  }
  return globalForSecrets.__ephemeralSessionSecret;
}

export function getTotpEncryptionKey(): Buffer {
  if (parsed.TOTP_ENCRYPTION_KEY) {
    return crypto.createHash('sha256').update(parsed.TOTP_ENCRYPTION_KEY, 'utf8').digest();
  }
  if (parsed.NODE_ENV === 'production') {
    throw new Error('TOTP_ENCRYPTION_KEY environment variable must be set in production.');
  }
  if (!globalForSecrets.__ephemeralTotpKey) {
    globalForSecrets.__ephemeralTotpKey = crypto.randomBytes(32);
  }
  return globalForSecrets.__ephemeralTotpKey;
}

export function getAppOrigin(): string {
  return parsed.APP_ORIGIN;
}

export function isProduction(): boolean {
  return parsed.NODE_ENV === 'production';
}
