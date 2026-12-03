import { describe, expect, it } from 'vitest';
import { decimalInputToMinor } from '@/lib/client-money';
import { buildCsvDocument, escapeCsvCell } from '@/lib/csv';
import { generateDemoIban, isValidIban, normalizeIban } from '@/lib/iban';
import { formatMinorUnits, parseMinorUnits } from '@/lib/money';
import { createTransferReviewToken, verifyTransferReviewToken } from '@/lib/review-token';

describe('IBAN validation & generator', () => {
  it('generates valid Mod-97 NL demo IBANs', () => {
    const iban = generateDemoIban('NL', '1234567890');
    expect(iban).toMatch(/^NL\d{2}OIST1234567890$/);
    expect(isValidIban(iban)).toBe(true);
  });

  it('rejects tampered check digits or malformed IBANs', () => {
    const valid = generateDemoIban('NL', '9876543210');
    const badCheck = Number(valid.slice(2, 4)) === 10 ? '11' : '10';
    const tampered = `${valid.slice(0, 2)}${badCheck}${valid.slice(4)}`;
    expect(isValidIban(tampered)).toBe(false);
    expect(isValidIban('NL00OIST123')).toBe(false);
    expect(normalizeIban(' nl12 oist 0000 0000 01 ')).toBe('NL12OIST0000000001');
  });
});

describe('Integer minor-unit money parsing & formatting', () => {
  it('converts decimal input strings without floating-point drift', () => {
    expect(decimalInputToMinor('19.99')).toBe(1999n);
    expect(decimalInputToMinor('19,99')).toBe(1999n);
    expect(decimalInputToMinor('500')).toBe(50_000n);
    expect(decimalInputToMinor('0.01')).toBe(1n);
    expect(decimalInputToMinor('0.00')).toBeNull();
    expect(decimalInputToMinor('-5.00')).toBeNull();
    expect(decimalInputToMinor('12.345')).toBeNull();
  });

  it('rejects floats in server parseMinorUnits', () => {
    expect(parseMinorUnits(12345)).toBe(12345n);
    expect(parseMinorUnits('50000')).toBe(50000n);
    expect(() => parseMinorUnits(12.34)).toThrow();
    expect(() => parseMinorUnits(0)).toThrow();
    expect(() => parseMinorUnits(-100)).toThrow();
  });

  it('formats BigInt minor units cleanly in EN and NL locales', () => {
    expect(formatMinorUnits(123456n, 'EUR', 'en')).toBe('€1,234.56');
    expect(formatMinorUnits(123456n, 'EUR', 'nl')).toBe('€1.234,56');
    expect(formatMinorUnits(-500n, 'USD', 'en')).toBe('-$5.00');
  });
});

describe('CSV neutralization & review tokens', () => {
  it('neutralizes formula injection characters in CSV cells', () => {
    expect(escapeCsvCell('=CMD("calc")')).toBe('"\'=CMD(""calc"")"');
    expect(escapeCsvCell('+1+1')).toBe('"\'+1+1"');
    expect(escapeCsvCell('-SUM(A1)')).toBe('"\'-SUM(A1)"');
    expect(escapeCsvCell('@evil')).toBe('"\'@evil"');
    const csv = buildCsvDocument(['Desc'], [['Rent payment']]);
    expect(csv).toBe('"Desc"\r\n"Rent payment"');
  });

  it('signs and verifies transfer review tokens bound to userId', () => {
    const { reviewToken } = createTransferReviewToken({
      userId: 'user_alice',
      fromAccountId: 'acc_1',
      toAccountId: 'acc_2',
      toIban: 'NL12OIST0000000002',
      currency: 'EUR',
      amountMinor: '25000',
      description: 'Invoice',
    });

    const ok = verifyTransferReviewToken(reviewToken, 'user_alice');
    expect(ok?.amountMinor).toBe('25000');
    expect(verifyTransferReviewToken(reviewToken, 'user_mallory')).toBeNull();
    expect(verifyTransferReviewToken(`${reviewToken}x`, 'user_alice')).toBeNull();
  });
});
