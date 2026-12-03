import type { Currency } from '@prisma/client';

export const STEP_UP_THRESHOLD_MINOR = 50_000n; // €500.00
export const HIGH_VALUE_FLAG_THRESHOLD_MINOR = 500_000n; // €5,000.00
export const VELOCITY_FLAG_PRIOR_COUNT = 5; // 6th+ transfer within window triggers flag
export const VELOCITY_WINDOW_MS = 10 * 60 * 1000; // 10 minutes
export const STEP_UP_FRESHNESS_MS = 5 * 60 * 1000; // 5 minutes

const CURRENCY_SYMBOLS: Record<Currency, string> = {
  EUR: '€',
  USD: '$',
  GBP: '£',
};

/**
 * Parses a strictly non-negative integer minor-unit value without floats.
 * Accepts bigint, safe integer number, or unsigned integer string.
 */
export function parseMinorUnits(value: unknown, options: { allowZero?: boolean } = {}): bigint {
  let parsed: bigint;

  if (typeof value === 'bigint') {
    parsed = value;
  } else if (typeof value === 'number') {
    if (!Number.isSafeInteger(value)) {
      throw new Error('Amount must be a safe integer in minor units (cents).');
    }
    parsed = BigInt(value);
  } else if (typeof value === 'string') {
    const trimmed = value.trim();
    if (!/^\d+$/.test(trimmed)) {
      throw new Error('Amount must be an unsigned integer string in minor units (cents).');
    }
    parsed = BigInt(trimmed);
  } else {
    throw new Error('Invalid minor-unit amount.');
  }

  if (options.allowZero ? parsed < 0n : parsed <= 0n) {
    throw new Error(
      options.allowZero ? 'Amount cannot be negative.' : 'Amount must be greater than zero.',
    );
  }

  return parsed;
}

/**
 * Formats minor units accurately using BigInt integer division and remainder.
 */
export function formatMinorUnits(
  amountMinor: bigint,
  currency: Currency,
  locale: 'en' | 'nl' = 'en',
): string {
  const negative = amountMinor < 0n;
  const abs = negative ? -amountMinor : amountMinor;
  const whole = abs / 100n;
  const cents = (abs % 100n).toString().padStart(2, '0');

  const wholeDigits = whole.toString();
  const groupSep = locale === 'nl' ? '.' : ',';
  const decSep = locale === 'nl' ? ',' : '.';
  const groupedWhole = wholeDigits.replace(/\B(?=(\d{3})+(?!\d))/g, groupSep);

  return `${negative ? '-' : ''}${CURRENCY_SYMBOLS[currency]}${groupedWhole}${decSep}${cents}`;
}
