import crypto from 'node:crypto';

const IBAN_REGEX = /^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$/;

export function normalizeIban(raw: string): string {
  return raw.replace(/\s+/g, '').toUpperCase();
}

/**
 * Computes ISO 13616 / Mod-97 checksum for an IBAN string.
 */
export function isValidIban(raw: string): boolean {
  const iban = normalizeIban(raw);
  if (!IBAN_REGEX.test(iban)) return false;

  const rearranged = iban.slice(4) + iban.slice(0, 4);
  let remainder = 0;

  for (const ch of rearranged) {
    const code = ch.charCodeAt(0);
    if (code >= 48 && code <= 57) {
      remainder = (remainder * 10 + (code - 48)) % 97;
    } else if (code >= 65 && code <= 90) {
      const numStr = String(code - 55);
      for (const digitChar of numStr) {
        remainder = (remainder * 10 + Number(digitChar)) % 97;
      }
    } else {
      return false;
    }
  }

  return remainder === 1;
}

/**
 * Generates a valid ISO 13616 Mod-97 demo NL IBAN under bank code OIST.
 */
export function generateDemoIban(countryCode: 'NL' = 'NL', accountDigits?: string): string {
  const bankCode = 'OIST';
  const digits =
    accountDigits?.replace(/\D/g, '').padStart(10, '0').slice(-10) ??
    String(crypto.randomInt(1000000000, 9999999999));

  const bban = `${bankCode}${digits}`;
  const numericExpansion = `${bban}${countryCode}00`
    .split('')
    .map((ch) => {
      const code = ch.charCodeAt(0);
      return code >= 65 && code <= 90 ? String(code - 55) : ch;
    })
    .join('');

  let remainder = 0;
  for (const digit of numericExpansion) {
    remainder = (remainder * 10 + Number(digit)) % 97;
  }

  const checkDigits = String(98 - remainder).padStart(2, '0');
  return `${countryCode}${checkDigits}${bban}`;
}

export function formatIban(iban: string): string {
  return normalizeIban(iban)
    .replace(/(.{4})/g, '$1 ')
    .trim();
}
