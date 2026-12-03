'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { CreditCard, Lock, Unlock } from 'lucide-react';
import { AppShell } from '@/components/app-shell';
import { useApp } from '@/components/providers';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Alert, Badge, Input, Label, Skeleton } from '@/components/ui/controls';
import {
  CurrencyCode,
  decimalInputToMinor,
  formatIbanSpaces,
  formatMinorForDisplay,
} from '@/lib/client-money';
import { apiFetch, createClientIdempotencyKey } from '@/lib/utils';

interface VirtualCardDto {
  id: string;
  last4: string;
  brand: string;
  expiryMonth: number;
  expiryYear: number;
  isFrozen: boolean;
  monthlyLimitMinor: string;
  spentThisMonthMinor: string;
  account: {
    id: string;
    iban: string;
    currency: CurrencyCode;
    status: string;
  };
}

export default function CardsPage() {
  const { locale, t } = useApp();

  const [cards, setCards] = useState<VirtualCardDto[]>([]);
  const [limitInputs, setLimitInputs] = useState<Record<string, string>>({});
  const [spendInputs, setSpendInputs] = useState<
    Record<string, { merchant: string; amount: string }>
  >({});
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const loadCards = useCallback(async () => {
    try {
      const res = await apiFetch<{ cards: VirtualCardDto[] }>('/api/cards');
      setCards(res.cards);
      const nextLimits: Record<string, string> = {};
      const nextSpend: Record<string, { merchant: string; amount: string }> = {};
      for (const c of res.cards) {
        const minor = BigInt(c.monthlyLimitMinor);
        nextLimits[c.id] =
          `${(minor / 100n).toString()}.${(minor % 100n).toString().padStart(2, '0')}`;
        nextSpend[c.id] = spendInputs[c.id] ?? { merchant: 'Albert Heijn Demo', amount: '18.50' };
      }
      setLimitInputs(nextLimits);
      setSpendInputs(nextSpend);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load virtual cards.');
    } finally {
      setLoading(false);
    }
  }, [spendInputs]);

  useEffect(() => {
    void loadCards();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  async function toggleFreeze(card: VirtualCardDto) {
    setError(null);
    setNotice(null);
    setBusyId(card.id);
    try {
      await apiFetch(`/api/cards/${card.id}`, {
        method: 'PATCH',
        body: JSON.stringify({ isFrozen: !card.isFrozen }),
      });
      await loadCards();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not update card.');
    } finally {
      setBusyId(null);
    }
  }

  async function saveLimit(card: VirtualCardDto) {
    setError(null);
    setNotice(null);
    const minor = decimalInputToMinor(limitInputs[card.id] ?? '', { allowZero: true });
    if (minor === null) {
      setError('Enter a valid non-negative limit.');
      return;
    }
    setBusyId(card.id);
    try {
      await apiFetch(`/api/cards/${card.id}`, {
        method: 'PATCH',
        body: JSON.stringify({ monthlyLimitMinor: minor.toString() }),
      });
      setNotice('Monthly spending limit updated.');
      await loadCards();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not update limit.');
    } finally {
      setBusyId(null);
    }
  }

  async function simulateSpend(card: VirtualCardDto) {
    setError(null);
    setNotice(null);
    const form = spendInputs[card.id] ?? { merchant: 'Demo Store', amount: '10.00' };
    const minor = decimalInputToMinor(form.amount);
    if (!minor) {
      setError('Enter a valid positive purchase amount.');
      return;
    }
    setBusyId(card.id);
    try {
      await apiFetch(`/api/cards/${card.id}/spend`, {
        method: 'POST',
        headers: { 'Idempotency-Key': createClientIdempotencyKey('card') },
        body: JSON.stringify({
          merchantName: form.merchant,
          amountMinor: minor.toString(),
        }),
      });
      setNotice(`Simulated charge at ${form.merchant} posted.`);
      await loadCards();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Simulated card charge declined.');
    } finally {
      setBusyId(null);
    }
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight">{t.cards.title}</h1>
          <p className="mt-1 text-sm text-[var(--muted-foreground)]">{t.cards.subtitle}</p>
        </div>

        {error && <Alert variant="danger">{error}</Alert>}
        {notice && <Alert variant="success">{notice}</Alert>}

        {loading ? (
          <Skeleton className="h-64 w-full" />
        ) : (
          <div className="grid gap-6 lg:grid-cols-2">
            {cards.map((card) => {
              const limit = BigInt(card.monthlyLimitMinor);
              const spent = BigInt(card.spentThisMonthMinor);
              const pct = limit > 0n ? Math.min(100, Number((spent * 100n) / limit)) : 100;

              return (
                <Card key={card.id}>
                  <CardHeader>
                    <div className="flex items-center justify-between">
                      <CardTitle className="flex items-center gap-2 text-base">
                        <CreditCard className="h-4 w-4 text-[var(--primary)]" />
                        {card.account.currency} Virtual Debit •••• {card.last4}
                      </CardTitle>
                      <Badge variant={card.isFrozen ? 'danger' : 'success'}>
                        {card.isFrozen ? t.cards.frozen : t.cards.active}
                      </Badge>
                    </div>
                    <CardDescription className="font-mono text-xs">
                      IBAN {formatIbanSpaces(card.account.iban)} • Exp{' '}
                      {String(card.expiryMonth).padStart(2, '0')}/{card.expiryYear}
                    </CardDescription>
                  </CardHeader>

                  <CardContent className="space-y-5">
                    <div className="rounded-xl bg-slate-900 p-5 text-white shadow-sm">
                      <div className="flex items-center justify-between text-xs opacity-80">
                        <span>OISTARS DEMO VISA</span>
                        <span>{card.account.currency}</span>
                      </div>
                      <p className="mt-4 font-mono text-lg tracking-widest">
                        4532 •••• •••• {card.last4}
                      </p>
                      <p className="mt-3 text-xs opacity-80">
                        EXP {String(card.expiryMonth).padStart(2, '0')}/
                        {String(card.expiryYear).slice(-2)}
                      </p>
                    </div>

                    <div className="space-y-1.5">
                      <div className="flex justify-between text-xs font-semibold">
                        <span>
                          {t.cards.spentThisMonth}:{' '}
                          {formatMinorForDisplay(
                            card.spentThisMonthMinor,
                            card.account.currency,
                            locale,
                          )}
                        </span>
                        <span>
                          {t.cards.monthlyLimit}:{' '}
                          {formatMinorForDisplay(
                            card.monthlyLimitMinor,
                            card.account.currency,
                            locale,
                          )}
                        </span>
                      </div>
                      <div className="h-2.5 w-full overflow-hidden rounded-full bg-[var(--muted)]">
                        <div
                          className="h-full bg-[var(--primary)] transition-all"
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                    </div>

                    <div className="flex flex-wrap gap-2">
                      <Button
                        type="button"
                        variant={card.isFrozen ? 'default' : 'destructive'}
                        disabled={busyId === card.id}
                        onClick={() => toggleFreeze(card)}
                      >
                        {card.isFrozen ? (
                          <>
                            <Unlock className="h-4 w-4" />
                            {t.cards.unfreeze}
                          </>
                        ) : (
                          <>
                            <Lock className="h-4 w-4" />
                            {t.cards.freeze}
                          </>
                        )}
                      </Button>
                    </div>

                    <div className="flex items-end gap-2 border-t border-[var(--border)] pt-4">
                      <div className="flex-1 space-y-1">
                        <Label htmlFor={`limit-${card.id}`}>{t.cards.monthlyLimit}</Label>
                        <Input
                          id={`limit-${card.id}`}
                          inputMode="decimal"
                          value={limitInputs[card.id] ?? ''}
                          onChange={(e) =>
                            setLimitInputs((prev) => ({ ...prev, [card.id]: e.target.value }))
                          }
                        />
                      </div>
                      <Button
                        type="button"
                        variant="outline"
                        disabled={busyId === card.id}
                        onClick={() => saveLimit(card)}
                      >
                        {t.cards.saveLimit}
                      </Button>
                    </div>

                    <div className="space-y-2 border-t border-[var(--border)] pt-4">
                      <p className="text-xs font-bold uppercase text-[var(--muted-foreground)]">
                        {t.cards.simulateTitle}
                      </p>
                      <div className="flex flex-wrap items-end gap-2">
                        <Input
                          aria-label={t.cards.merchant}
                          className="min-w-[140px] flex-1"
                          value={spendInputs[card.id]?.merchant ?? ''}
                          onChange={(e) =>
                            setSpendInputs((prev) => ({
                              ...prev,
                              [card.id]: {
                                merchant: e.target.value,
                                amount: prev[card.id]?.amount ?? '10.00',
                              },
                            }))
                          }
                        />
                        <Input
                          aria-label="Purchase amount"
                          className="w-28"
                          inputMode="decimal"
                          value={spendInputs[card.id]?.amount ?? ''}
                          onChange={(e) =>
                            setSpendInputs((prev) => ({
                              ...prev,
                              [card.id]: {
                                merchant: prev[card.id]?.merchant ?? 'Demo Store',
                                amount: e.target.value,
                              },
                            }))
                          }
                        />
                        <Button
                          type="button"
                          variant="secondary"
                          disabled={busyId === card.id}
                          onClick={() => simulateSpend(card)}
                        >
                          {t.cards.charge}
                        </Button>
                      </div>
                    </div>
                  </CardContent>
                </Card>
              );
            })}
          </div>
        )}
      </div>
    </AppShell>
  );
}
