'use client';

import React, { Suspense, useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { ArrowDownLeft, ArrowLeftRight, ArrowUpRight, PlusCircle, Wallet } from 'lucide-react';
import { AppShell } from '@/components/app-shell';
import { useApp } from '@/components/providers';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Alert, Badge, Skeleton } from '@/components/ui/controls';
import { CurrencyCode, formatIbanSpaces, formatMinorForDisplay } from '@/lib/client-money';
import { apiFetch } from '@/lib/utils';

interface BankAccountDto {
  id: string;
  iban: string;
  currency: CurrencyCode;
  balanceMinor: string;
  status: 'ACTIVE' | 'FROZEN';
  isPrimary: boolean;
}

interface TransactionDto {
  id: string;
  type: string;
  status: string;
  direction: 'DEBIT' | 'CREDIT';
  currency: CurrencyCode;
  amountMinor: string;
  description: string;
  counterpartyName: string;
  counterpartyIban: string | null;
  createdAt: string;
}

interface MonthlyPoint {
  month: string;
  incomeMinor: string;
  spendingMinor: string;
}

function DashboardContent() {
  const { locale, t } = useApp();
  const searchParams = useSearchParams();
  const topupParam = searchParams.get('topup');
  const sessionIdParam = searchParams.get('session_id');

  const [accounts, setAccounts] = useState<BankAccountDto[]>([]);
  const [recentTxs, setRecentTxs] = useState<TransactionDto[]>([]);
  const [monthly, setMonthly] = useState<MonthlyPoint[]>([]);
  const [loading, setLoading] = useState(true);
  const [openingCurrency, setOpeningCurrency] = useState<'USD' | 'GBP' | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [topupBanner, setTopupBanner] = useState<'settled' | 'pending' | 'cancelled' | null>(null);

  const loadData = useCallback(async () => {
    try {
      const [accRes, txRes] = await Promise.all([
        apiFetch<{ accounts: BankAccountDto[] }>('/api/accounts'),
        apiFetch<{ items: TransactionDto[]; monthlySummary: MonthlyPoint[] }>(
          '/api/transactions?pageSize=6',
        ),
      ]);
      setAccounts(accRes.accounts);
      setRecentTxs(txRes.items);
      setMonthly(txRes.monthlySummary);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load dashboard.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  useEffect(() => {
    if (topupParam === 'cancelled') {
      setTopupBanner('cancelled');
      return;
    }
    if (topupParam === 'success' && sessionIdParam) {
      setTopupBanner('pending');
      let attempts = 0;
      const timer = setInterval(async () => {
        attempts += 1;
        try {
          const res = await apiFetch<{ settled: boolean }>(
            `/api/topups/status?sessionId=${encodeURIComponent(sessionIdParam)}`,
          );
          if (res.settled) {
            setTopupBanner('settled');
            clearInterval(timer);
            void loadData();
          } else if (attempts >= 8) {
            clearInterval(timer);
          }
        } catch {
          clearInterval(timer);
        }
      }, 1500);
      return () => clearInterval(timer);
    }
  }, [topupParam, sessionIdParam, loadData]);

  async function handleOpenSubAccount(currency: 'USD' | 'GBP') {
    setError(null);
    setOpeningCurrency(currency);
    try {
      await apiFetch('/api/accounts', {
        method: 'POST',
        body: JSON.stringify({ currency }),
      });
      await loadData();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to open sub-account.');
    } finally {
      setOpeningCurrency(null);
    }
  }

  const hasUsd = accounts.some((a) => a.currency === 'USD');
  const hasGbp = accounts.some((a) => a.currency === 'GBP');

  const maxChartMinor = monthly.reduce((acc, m) => {
    const inc = BigInt(m.incomeMinor);
    const spd = BigInt(m.spendingMinor);
    return inc > acc ? (spd > inc ? spd : inc) : spd > acc ? spd : acc;
  }, 100n);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-extrabold tracking-tight">{t.dashboard.title}</h1>
        <div className="flex flex-wrap gap-2">
          <Link href="/topup">
            <Button variant="outline">
              <PlusCircle className="h-4 w-4" />
              {t.dashboard.quickTopUp}
            </Button>
          </Link>
          <Link href="/transfers">
            <Button>
              <ArrowLeftRight className="h-4 w-4" />
              {t.dashboard.quickTransfer}
            </Button>
          </Link>
        </div>
      </div>

      {topupBanner === 'settled' && <Alert variant="success">{t.dashboard.topupSettled}</Alert>}
      {topupBanner === 'pending' && <Alert variant="info">{t.dashboard.topupPending}</Alert>}
      {topupBanner === 'cancelled' && <Alert variant="warning">{t.dashboard.topupCancelled}</Alert>}
      {error && <Alert variant="danger">{error}</Alert>}

      {/* Accounts Grid */}
      <section aria-label={t.dashboard.totalLiquidity} className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-base font-bold text-[var(--muted-foreground)]">
            {t.dashboard.totalLiquidity}
          </h2>
          <div className="flex flex-wrap gap-2">
            {!hasUsd && (
              <Button
                variant="outline"
                size="sm"
                disabled={openingCurrency !== null}
                onClick={() => handleOpenSubAccount('USD')}
              >
                {openingCurrency === 'USD' ? '...' : t.dashboard.openUsd}
              </Button>
            )}
            {!hasGbp && (
              <Button
                variant="outline"
                size="sm"
                disabled={openingCurrency !== null}
                onClick={() => handleOpenSubAccount('GBP')}
              >
                {openingCurrency === 'GBP' ? '...' : t.dashboard.openGbp}
              </Button>
            )}
          </div>
        </div>

        {loading ? (
          <div className="grid gap-4 md:grid-cols-3">
            <Skeleton className="h-36" />
            <Skeleton className="h-36" />
          </div>
        ) : (
          <div className="grid gap-4 md:grid-cols-3">
            {accounts.map((acc) => (
              <Card key={acc.id}>
                <CardHeader className="pb-2">
                  <div className="flex items-center justify-between">
                    <span className="inline-flex items-center gap-1.5 text-sm font-bold">
                      <Wallet className="h-4 w-4 text-[var(--primary)]" />
                      {acc.currency} {acc.isPrimary ? 'Checking' : 'Sub-Account'}
                    </span>
                    <Badge variant={acc.status === 'ACTIVE' ? 'success' : 'danger'}>
                      {acc.status}
                    </Badge>
                  </div>
                  <CardDescription className="font-mono text-xs">
                    {formatIbanSpaces(acc.iban)}
                  </CardDescription>
                </CardHeader>
                <CardContent>
                  <p className="text-2xl font-extrabold tracking-tight">
                    {formatMinorForDisplay(acc.balanceMinor, acc.currency, locale)}
                  </p>
                </CardContent>
              </Card>
            ))}
          </div>
        )}
      </section>

      {/* Cash Flow Chart */}
      <Card>
        <CardHeader>
          <CardTitle className="text-base">{t.dashboard.cashFlowChart}</CardTitle>
          <CardDescription>
            {t.dashboard.income} vs. {t.dashboard.spending}
          </CardDescription>
        </CardHeader>
        <CardContent>
          {loading ? (
            <Skeleton className="h-44 w-full" />
          ) : monthly.length === 0 ? (
            <p className="py-8 text-center text-sm text-[var(--muted-foreground)]">
              {t.dashboard.noTransactions}
            </p>
          ) : (
            <div className="space-y-3">
              <div className="flex items-center gap-4 text-xs font-semibold">
                <span className="inline-flex items-center gap-1.5">
                  <span className="h-3 w-3 rounded-sm bg-emerald-600" />
                  {t.dashboard.income}
                </span>
                <span className="inline-flex items-center gap-1.5">
                  <span className="h-3 w-3 rounded-sm bg-[var(--primary)]" />
                  {t.dashboard.spending}
                </span>
              </div>
              <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-6">
                {monthly.map((m) => {
                  const incPct = Number((BigInt(m.incomeMinor) * 100n) / maxChartMinor);
                  const spdPct = Number((BigInt(m.spendingMinor) * 100n) / maxChartMinor);
                  return (
                    <div
                      key={m.month}
                      className="space-y-1.5 rounded-lg border border-[var(--border)] p-3"
                    >
                      <div className="flex h-24 items-end gap-2">
                        <div
                          className="w-1/2 rounded-t bg-emerald-600 transition-all"
                          style={{ height: `${Math.max(4, incPct)}%` }}
                          title={`${t.dashboard.income}: ${formatMinorForDisplay(m.incomeMinor, 'EUR', locale)}`}
                        />
                        <div
                          className="w-1/2 rounded-t bg-[var(--primary)] transition-all"
                          style={{ height: `${Math.max(4, spdPct)}%` }}
                          title={`${t.dashboard.spending}: ${formatMinorForDisplay(m.spendingMinor, 'EUR', locale)}`}
                        />
                      </div>
                      <p className="text-center text-xs font-bold">{m.month}</p>
                    </div>
                  );
                })}
              </div>
            </div>
          )}
        </CardContent>
      </Card>

      {/* Recent Transactions */}
      <Card>
        <CardHeader className="flex flex-row items-center justify-between">
          <CardTitle className="text-base">{t.dashboard.recentTransactions}</CardTitle>
          <Link
            href="/transactions"
            className="text-sm font-semibold text-[var(--primary)] underline"
          >
            {t.dashboard.viewAll}
          </Link>
        </CardHeader>
        <CardContent>
          {loading ? (
            <div className="space-y-2">
              <Skeleton className="h-12 w-full" />
              <Skeleton className="h-12 w-full" />
              <Skeleton className="h-12 w-full" />
            </div>
          ) : recentTxs.length === 0 ? (
            <p className="py-8 text-center text-sm text-[var(--muted-foreground)]">
              {t.dashboard.noTransactions}
            </p>
          ) : (
            <ul className="divide-y divide-[var(--border)]">
              {recentTxs.map((tx) => (
                <li key={tx.id} className="flex items-center justify-between gap-3 py-3">
                  <div className="flex min-w-0 items-center gap-3">
                    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[var(--muted)]">
                      {tx.direction === 'CREDIT' ? (
                        <ArrowDownLeft className="h-4 w-4 text-emerald-600" />
                      ) : (
                        <ArrowUpRight className="h-4 w-4 text-[var(--primary)]" />
                      )}
                    </span>
                    <div className="min-w-0">
                      <p className="truncate text-sm font-semibold">{tx.counterpartyName}</p>
                      <p className="truncate text-xs text-[var(--muted-foreground)]">
                        {tx.description} • {new Date(tx.createdAt).toLocaleDateString()}
                      </p>
                    </div>
                  </div>
                  <div className="shrink-0 text-right">
                    <p
                      className={
                        tx.direction === 'CREDIT'
                          ? 'text-sm font-bold text-emerald-700 dark:text-emerald-400'
                          : 'text-sm font-bold'
                      }
                    >
                      {tx.direction === 'CREDIT' ? '+' : '-'}
                      {formatMinorForDisplay(tx.amountMinor, tx.currency, locale)}
                    </p>
                    {tx.status === 'FLAGGED' && (
                      <Badge variant="warning" className="mt-1">
                        FLAGGED
                      </Badge>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </CardContent>
      </Card>
    </div>
  );
}

export default function DashboardPage() {
  return (
    <AppShell>
      <Suspense fallback={<Skeleton className="h-64 w-full" />}>
        <DashboardContent />
      </Suspense>
    </AppShell>
  );
}
