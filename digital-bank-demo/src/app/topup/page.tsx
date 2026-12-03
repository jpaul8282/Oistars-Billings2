'use client';

import React, { useEffect, useState } from 'react';
import { CreditCard, PlusCircle } from 'lucide-react';
import { AppShell } from '@/components/app-shell';
import { useApp } from '@/components/providers';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Alert, Input, Label, Skeleton } from '@/components/ui/controls';
import {
  CurrencyCode,
  decimalInputToMinor,
  formatIbanSpaces,
  formatMinorForDisplay,
} from '@/lib/client-money';
import { apiFetch, createClientIdempotencyKey } from '@/lib/utils';

interface BankAccountDto {
  id: string;
  iban: string;
  currency: CurrencyCode;
  balanceMinor: string;
  status: 'ACTIVE' | 'FROZEN';
}

export default function TopUpPage() {
  const { locale, t } = useApp();

  const [accounts, setAccounts] = useState<BankAccountDto[]>([]);
  const [accountId, setAccountId] = useState('');
  const [amountInput, setAmountInput] = useState('50.00');
  const [paymentMethod, setPaymentMethod] = useState<'all' | 'ideal' | 'card' | 'sepa_debit'>(
    'all',
  );
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void apiFetch<{ accounts: BankAccountDto[] }>('/api/accounts')
      .then((res) => {
        setAccounts(res.accounts);
        if (res.accounts[0]) {
          setAccountId(res.accounts[0].id);
        }
      })
      .catch((err) => setError(err instanceof Error ? err.message : 'Failed to load accounts.'))
      .finally(() => setLoading(false));
  }, []);

  const selectedAccount = accounts.find((a) => a.id === accountId);

  async function handleCheckout(e: React.FormEvent) {
    e.preventDefault();
    setError(null);

    const amountMinor = decimalInputToMinor(amountInput);
    if (!amountMinor || amountMinor < 100n || amountMinor > 1_000_000n) {
      setError('Enter an amount between 1.00 and 10,000.00.');
      return;
    }

    setSubmitting(true);
    try {
      const idempotencyKey = createClientIdempotencyKey('topup');
      const res = await apiFetch<{ sessionId: string; checkoutUrl: string | null }>(
        '/api/topups/checkout',
        {
          method: 'POST',
          headers: { 'Idempotency-Key': idempotencyKey },
          body: JSON.stringify({
            accountId,
            amountMinor: amountMinor.toString(),
            paymentMethod: selectedAccount?.currency === 'EUR' ? paymentMethod : 'card',
            idempotencyKey,
          }),
        },
      );
      if (res.checkoutUrl) {
        window.location.assign(res.checkoutUrl);
      } else {
        setError('Stripe Checkout URL was not returned.');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not initiate top-up checkout.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AppShell>
      <div className="mx-auto max-w-xl space-y-6">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight">{t.topup.title}</h1>
          <p className="mt-1 text-sm text-[var(--muted-foreground)]">{t.topup.subtitle}</p>
        </div>

        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-base">
              <CreditCard className="h-4 w-4 text-[var(--primary)]" />
              Stripe Test Checkout
            </CardTitle>
            <CardDescription>
              Use Stripe test cards or iDEAL test bank flow. Zero real money is charged.
            </CardDescription>
          </CardHeader>
          <CardContent>
            {error && (
              <Alert variant="danger" className="mb-4">
                {error}
              </Alert>
            )}

            {loading ? (
              <Skeleton className="h-48 w-full" />
            ) : (
              <form onSubmit={handleCheckout} className="space-y-4">
                <div className="space-y-1.5">
                  <Label htmlFor="topupAccount">{t.topup.targetAccount}</Label>
                  <select
                    id="topupAccount"
                    value={accountId}
                    onChange={(e) => setAccountId(e.target.value)}
                    className="flex min-h-11 w-full rounded-lg border border-[var(--border)] bg-[var(--card)] px-3 text-sm"
                  >
                    {accounts.map((acc) => (
                      <option key={acc.id} value={acc.id}>
                        {acc.currency} — {formatIbanSpaces(acc.iban)} (
                        {formatMinorForDisplay(acc.balanceMinor, acc.currency, locale)})
                      </option>
                    ))}
                  </select>
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="topupAmount">{t.topup.amount}</Label>
                  <Input
                    id="topupAmount"
                    inputMode="decimal"
                    required
                    value={amountInput}
                    onChange={(e) => setAmountInput(e.target.value)}
                    placeholder="50.00"
                  />
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="topupMethod">{t.topup.method}</Label>
                  <select
                    id="topupMethod"
                    value={selectedAccount?.currency === 'EUR' ? paymentMethod : 'card'}
                    onChange={(e) =>
                      setPaymentMethod(e.target.value as 'all' | 'ideal' | 'card' | 'sepa_debit')
                    }
                    className="flex min-h-11 w-full rounded-lg border border-[var(--border)] bg-[var(--card)] px-3 text-sm"
                  >
                    {selectedAccount?.currency === 'EUR' ? (
                      <>
                        <option value="all">{t.topup.methodAll}</option>
                        <option value="ideal">{t.topup.methodIdeal}</option>
                        <option value="card">{t.topup.methodCard}</option>
                        <option value="sepa_debit">{t.topup.methodSepa}</option>
                      </>
                    ) : (
                      <option value="card">{t.topup.methodCard}</option>
                    )}
                  </select>
                </div>

                <Button type="submit" className="w-full" disabled={submitting || !accountId}>
                  <PlusCircle className="h-4 w-4" />
                  {submitting ? '...' : t.topup.launchCheckout}
                </Button>
              </form>
            )}
          </CardContent>
        </Card>
      </div>
    </AppShell>
  );
}
