export type CurrencyCode = 'EUR' | 'USD' | 'GBP';

const SYMBOLS: Record<CurrencyCode, string> = {
  EUR: '€',
  USD: '$',
  GBP: '£',
};

/**
 * Exact string-to-BigInt minor units conversion without floating-point rounding.
 * Accepts "12.34", "12,34", or "500". Returns null if invalid or <= 0.
 */
export function decimalInputToMinor(
  raw: string,
  options: { allowZero?: boolean } = {},
): bigint | null {
  const cleaned = raw.trim().replace(/\s+/g, '');
  const match = /^(\d+)(?:[.,](\d{1,2}))?$/.exec(cleaned);
  if (!match) return null;

  const whole = BigInt(match[1] ?? '0');
  const fracStr = (match[2] ?? '').padEnd(2, '0');
  const frac = BigInt(fracStr);
  const total = whole * 100n + frac;

  if (options.allowZero ? total < 0n : total <= 0n) {
    return null;
  }
  return total;
}

export function formatMinorForDisplay(
  minorInput: string | bigint,
  currency: CurrencyCode,
  locale: 'en' | 'nl' = 'en',
): string {
  const minor = typeof minorInput === 'bigint' ? minorInput : BigInt(minorInput);
  const negative = minor < 0n;
  const abs = negative ? -minor : minor;
  const whole = (abs / 100n).toString();
  const cents = (abs % 100n).toString().padStart(2, '0');

  const groupSep = locale === 'nl' ? '.' : ',';
  const decSep = locale === 'nl' ? ',' : '.';
  const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, groupSep);

  return `${negative ? '-' : ''}${SYMBOLS[currency]}${grouped}${decSep}${cents}`;
}

export function formatIbanSpaces(iban: string): string {
  return iban
    .replace(/\s+/g, '')
    .toUpperCase()
    .replace(/(.{4})/g, '$1 ')
    .trim();
}
