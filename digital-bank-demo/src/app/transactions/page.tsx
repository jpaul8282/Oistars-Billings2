'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { Download, Search } from 'lucide-react';
import { AppShell } from '@/components/app-shell';
import { useApp } from '@/components/providers';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Alert, Badge, Input, Label, Skeleton } from '@/components/ui/controls';
import {
  CurrencyCode,
  decimalInputToMinor,
  formatIbanSpaces,
  formatMinorForDisplay,
} from '@/lib/client-money';
import { apiFetch } from '@/lib/utils';

interface TxItem {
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

export default function TransactionsPage() {
  const { locale, t } = useApp();

  const [q, setQ] = useState('');
  const [type, setType] = useState('');
  const [status, setStatus] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [minEuro, setMinEuro] = useState('');
  const [maxEuro, setMaxEuro] = useState('');
  const [page, setPage] = useState(1);

  const [items, setItems] = useState<TxItem[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const pageSize = 15;

  const buildQueryString = useCallback(
    (includePage: boolean) => {
      const params = new URLSearchParams();
      if (q.trim()) params.set('q', q.trim());
      if (type) params.set('type', type);
      if (status) params.set('status', status);
      if (fromDate) params.set('fromDate', fromDate);
      if (toDate) params.set('toDate', toDate);
      if (minEuro.trim()) {
        const minMinor = decimalInputToMinor(minEuro, { allowZero: true });
        if (minMinor !== null) params.set('minAmountMinor', minMinor.toString());
      }
      if (maxEuro.trim()) {
        const maxMinor = decimalInputToMinor(maxEuro, { allowZero: true });
        if (maxMinor !== null) params.set('maxAmountMinor', maxMinor.toString());
      }
      if (includePage) {
        params.set('page', String(page));
        params.set('pageSize', String(pageSize));
      }
      return params.toString();
    },
    [q, type, status, fromDate, toDate, minEuro, maxEuro, page],
  );

  const loadTransactions = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const qs = buildQueryString(true);
      const res = await apiFetch<{ items: TxItem[]; total: number }>(`/api/transactions?${qs}`);
      setItems(res.items);
      setTotal(res.total);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load transactions.');
    } finally {
      setLoading(false);
    }
  }, [buildQueryString]);

  useEffect(() => {
    void loadTransactions();
  }, [loadTransactions]);

  const totalPages = Math.max(1, Math.ceil(total / pageSize));
  const exportHref = `/api/transactions/export?${buildQueryString(false)}`;

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h1 className="text-2xl font-extrabold tracking-tight">{t.history.title}</h1>
          <a href={exportHref}>
            <Button variant="outline">
              <Download className="h-4 w-4" />
              {t.history.exportCsv}
            </Button>
          </a>
        </div>

        <Card>
          <CardContent className="pt-5">
            <form
              onSubmit={(e) => {
                e.preventDefault();
                setPage(1);
                void loadTransactions();
              }}
              className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4"
            >
              <div className="space-y-1 sm:col-span-2">
                <Label htmlFor="searchQ">Search</Label>
                <div className="relative">
                  <Search className="pointer-events-none absolute left-3 top-3.5 h-4 w-4 text-[var(--muted-foreground)]" />
                  <Input
                    id="searchQ"
                    className="pl-9"
                    value={q}
                    onChange={(e) => setQ(e.target.value)}
                    placeholder={t.history.searchPlaceholder}
                  />
                </div>
              </div>

              <div className="space-y-1">
                <Label htmlFor="filterType">Type</Label>
                <select
                  id="filterType"
                  value={type}
                  onChange={(e) => setType(e.target.value)}
                  className="flex min-h-11 w-full rounded-lg border border-[var(--border)] bg-[var(--card)] px-3 text-sm"
                >
                  <option value="">{t.history.allTypes}</option>
                  <option value="TOP_UP">TOP_UP</option>
                  <option value="INTERNAL_TRANSFER">INTERNAL_TRANSFER</option>
                  <option value="CARD_SPEND">CARD_SPEND</option>
                </select>
              </div>

              <div className="space-y-1">
                <Label htmlFor="filterStatus">Status</Label>
                <select
                  id="filterStatus"
                  value={status}
                  onChange={(e) => setStatus(e.target.value)}
                  className="flex min-h-11 w-full rounded-lg border border-[var(--border)] bg-[var(--card)] px-3 text-sm"
                >
                  <option value="">{t.history.allStatuses}</option>
                  <option value="POSTED">POSTED</option>
                  <option value="FLAGGED">FLAGGED</option>
                </select>
              </div>

              <div className="space-y-1">
                <Label htmlFor="fromDate">{t.history.fromDate}</Label>
                <Input
                  id="fromDate"
                  type="date"
                  value={fromDate}
                  onChange={(e) => setFromDate(e.target.value)}
                />
              </div>

              <div className="space-y-1">
                <Label htmlFor="toDate">{t.history.toDate}</Label>
                <Input
                  id="toDate"
                  type="date"
                  value={toDate}
                  onChange={(e) => setToDate(e.target.value)}
                />
              </div>

              <div className="space-y-1">
                <Label htmlFor="minAmount">{t.history.minAmount}</Label>
                <Input
                  id="minAmount"
                  inputMode="decimal"
                  value={minEuro}
                  onChange={(e) => setMinEuro(e.target.value)}
                  placeholder="10.00"
                />
              </div>

              <div className="space-y-1">
                <Label htmlFor="maxAmount">{t.history.maxAmount}</Label>
                <Input
                  id="maxAmount"
                  inputMode="decimal"
                  value={maxEuro}
                  onChange={(e) => setMaxEuro(e.target.value)}
                  placeholder="1000.00"
                />
              </div>

              <div className="flex items-end gap-2 sm:col-span-2 lg:col-span-4">
                <Button type="submit">{t.history.applyFilters}</Button>
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => {
                    setQ('');
                    setType('');
                    setStatus('');
                    setFromDate('');
                    setToDate('');
                    setMinEuro('');
                    setMaxEuro('');
                    setPage(1);
                  }}
                >
                  {t.history.resetFilters}
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>

        {error && <Alert variant="danger">{error}</Alert>}

        <Card>
          <CardHeader>
            <CardTitle className="text-base">
              {total} {total === 1 ? 'record' : 'records'}
            </CardTitle>
          </CardHeader>
          <CardContent>
            {loading ? (
              <div className="space-y-2">
                <Skeleton className="h-12 w-full" />
                <Skeleton className="h-12 w-full" />
                <Skeleton className="h-12 w-full" />
              </div>
            ) : items.length === 0 ? (
              <p className="py-8 text-center text-sm text-[var(--muted-foreground)]">
                {t.history.empty}
              </p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-[var(--border)] text-xs uppercase text-[var(--muted-foreground)]">
                      <th className="py-2 pr-4">Date</th>
                      <th className="py-2 pr-4">Counterparty</th>
                      <th className="py-2 pr-4">Description</th>
                      <th className="py-2 pr-4">Type</th>
                      <th className="py-2 pr-4">Status</th>
                      <th className="py-2 text-right">Amount</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[var(--border)]">
                    {items.map((tx) => (
                      <tr key={tx.id}>
                        <td className="whitespace-nowrap py-3 pr-4 text-xs">
                          {new Date(tx.createdAt).toLocaleString()}
                        </td>
                        <td className="py-3 pr-4">
                          <div className="font-semibold">{tx.counterpartyName}</div>
                          {tx.counterpartyIban && (
                            <div className="font-mono text-xs text-[var(--muted-foreground)]">
                              {formatIbanSpaces(tx.counterpartyIban)}
                            </div>
                          )}
                        </td>
                        <td className="py-3 pr-4">{tx.description}</td>
                        <td className="whitespace-nowrap py-3 pr-4 text-xs font-semibold">
                          {tx.type}
                        </td>
                        <td className="py-3 pr-4">
                          <Badge variant={tx.status === 'FLAGGED' ? 'warning' : 'success'}>
                            {tx.status}
                          </Badge>
                        </td>
                        <td
                          className={
                            tx.direction === 'CREDIT'
                              ? 'whitespace-nowrap py-3 text-right font-bold text-emerald-700 dark:text-emerald-400'
                              : 'whitespace-nowrap py-3 text-right font-bold'
                          }
                        >
                          {tx.direction === 'CREDIT' ? '+' : '-'}
                          {formatMinorForDisplay(tx.amountMinor, tx.currency, locale)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            <div className="mt-4 flex items-center justify-between border-t border-[var(--border)] pt-4">
              <Button
                variant="outline"
                size="sm"
                disabled={page <= 1}
                onClick={() => setPage((p) => Math.max(1, p - 1))}
              >
                {t.history.prev}
              </Button>
              <span className="text-xs font-semibold">
                {page} / {totalPages}
              </span>
              <Button
                variant="outline"
                size="sm"
                disabled={page >= totalPages}
                onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
              >
                {t.history.next}
              </Button>
            </div>
          </CardContent>
        </Card>
      </div>
    </AppShell>
  );
}
