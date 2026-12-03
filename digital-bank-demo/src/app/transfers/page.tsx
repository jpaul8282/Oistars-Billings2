'use client';

import React, { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { ArrowLeftRight, CheckCircle2, ShieldAlert } from 'lucide-react';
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

interface BankAccountDto {
  id: string;
  iban: string;
  currency: CurrencyCode;
  balanceMinor: string;
  status: 'ACTIVE' | 'FROZEN';
}

interface ReviewResponse {
  review: {
    reviewToken: string;
    expiresAt: string;
    fromAccount: {
      id: string;
      iban: string;
      formattedIban: string;
      currency: CurrencyCode;
      balanceAfterMinor: string;
    };
    toAccount: {
      id: string;
      iban: string;
      formattedIban: string;
      recipientName: string;
      currency: CurrencyCode;
    };
    amountMinor: string;
    currency: CurrencyCode;
    description: string;
    requiresStepUp2FA: boolean;
    requires2FASetup: boolean;
    willFlagHighValue: boolean;
  };
}

interface ExecutedTx {
  id: string;
  status: string;
  currency: CurrencyCode;
  amountMinor: string;
  description: string;
  flaggedReason: string | null;
  createdAt: string;
}

export default function TransfersPage() {
  const { locale, t } = useApp();

  const [accounts, setAccounts] = useState<BankAccountDto[]>([]);
  const [fromAccountId, setFromAccountId] = useState('');
  const [toIban, setToIban] = useState('');
  const [amountInput, setAmountInput] = useState('');
  const [description, setDescription] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [idempotencyKey, setIdempotencyKey] = useState('');

  const [review, setReview] = useState<ReviewResponse['review'] | null>(null);
  const [receipt, setReceipt] = useState<ExecutedTx | null>(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadAccounts = useCallback(async () => {
    try {
      const res = await apiFetch<{ accounts: BankAccountDto[] }>('/api/accounts');
      setAccounts(res.accounts);
      if (res.accounts[0] && !fromAccountId) {
        setFromAccountId(res.accounts[0].id);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load accounts.');
    } finally {
      setLoading(false);
    }
  }, [fromAccountId]);

  useEffect(() => {
    void loadAccounts();
  }, [loadAccounts]);

  async function handleReview(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    const minor = decimalInputToMinor(amountInput);
    if (!minor) {
      setError('Enter a valid positive amount (e.g., 25.50).');
      return;
    }

    setSubmitting(true);
    try {
      const res = await apiFetch<ReviewResponse>('/api/transfers/review', {
        method: 'POST',
        body: JSON.stringify({
          fromAccountId,
          toIban,
          amountMinor: minor.toString(),
          description,
        }),
      });
      setReview(res.review);
      setIdempotencyKey(createClientIdempotencyKey('trf'));
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not prepare transfer review.');
    } finally {
      setSubmitting(false);
    }
  }

  async function handleConfirm(e: React.FormEvent) {
    e.preventDefault();
    if (!review) return;
    setError(null);
    setSubmitting(true);
    try {
      const res = await apiFetch<{ transaction: ExecutedTx }>('/api/transfers', {
        method: 'POST',
        headers: { 'Idempotency-Key': idempotencyKey },
        body: JSON.stringify({
          reviewToken: review.reviewToken,
          idempotencyKey,
          ...(review.requiresStepUp2FA && totpCode ? { totpCode } : {}),
        }),
      });
      setReceipt(res.transaction);
      setReview(null);
      setTotpCode('');
      await loadAccounts();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Transfer execution failed.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AppShell>
      <div className="mx-auto max-w-xl space-y-6">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight">{t.transfers.title}</h1>
          <p className="mt-1 text-sm text-[var(--muted-foreground)]">{t.transfers.subtitle}</p>
        </div>

        {error && <Alert variant="danger">{error}</Alert>}

        {loading ? (
          <Skeleton className="h-64 w-full" />
        ) : receipt ? (
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2 text-emerald-700 dark:text-emerald-400">
                <CheckCircle2 className="h-5 w-5" />
                {t.transfers.receiptTitle}
              </CardTitle>
              <CardDescription>ID: {receipt.id}</CardDescription>
            </CardHeader>
            <CardContent className="space-y-3 text-sm">
              <div className="flex justify-between">
                <span className="text-[var(--muted-foreground)]">{t.transfers.amount}</span>
                <span className="font-bold">
                  {formatMinorForDisplay(receipt.amountMinor, receipt.currency, locale)}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-[var(--muted-foreground)]">Status</span>
                <Badge variant={receipt.status === 'FLAGGED' ? 'warning' : 'success'}>
                  {receipt.status}
                </Badge>
              </div>
              <div className="flex justify-between">
                <span className="text-[var(--muted-foreground)]">{t.transfers.description}</span>
                <span className="font-medium">{receipt.description}</span>
              </div>
              <Button
                className="mt-4 w-full"
                onClick={() => {
                  setReceipt(null);
                  setAmountInput('');
                  setDescription('');
                  setToIban('');
                }}
              >
                {t.transfers.newTransfer}
              </Button>
            </CardContent>
          </Card>
        ) : review ? (
          <Card>
            <CardHeader>
              <CardTitle>{t.transfers.reviewTitle}</CardTitle>
              <CardDescription>{t.transfers.reviewSubtitle}</CardDescription>
            </CardHeader>
            <CardContent>
              <form onSubmit={handleConfirm} className="space-y-4">
                <div className="space-y-2.5 rounded-lg border border-[var(--border)] bg-[var(--muted)] p-4 text-sm">
                  <div className="flex justify-between gap-2">
                    <span className="text-[var(--muted-foreground)]">
                      {t.transfers.recipientName}
                    </span>
                    <span className="font-bold">{review.toAccount.recipientName}</span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-[var(--muted-foreground)]">
                      {t.transfers.recipientIban}
                    </span>
                    <span className="font-mono font-semibold">
                      {review.toAccount.formattedIban}
                    </span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-[var(--muted-foreground)]">{t.transfers.amount}</span>
                    <span className="text-base font-extrabold">
                      {formatMinorForDisplay(review.amountMinor, review.currency, locale)}
                    </span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-[var(--muted-foreground)]">
                      {t.transfers.balanceAfter}
                    </span>
                    <span className="font-semibold">
                      {formatMinorForDisplay(
                        review.fromAccount.balanceAfterMinor,
                        review.currency,
                        locale,
                      )}
                    </span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-[var(--muted-foreground)]">
                      {t.transfers.description}
                    </span>
                    <span>{review.description}</span>
                  </div>
                </div>

                {review.willFlagHighValue && (
                  <Alert variant="warning" className="flex items-center gap-2">
                    <ShieldAlert className="h-4 w-4 shrink-0" />
                    <span>{t.transfers.highValueWarning}</span>
                  </Alert>
                )}

                {review.requires2FASetup ? (
                  <Alert variant="danger" className="space-y-2">
                    <p>{t.transfers.stepUpSetupMissing}</p>
                    <Link href="/security" className="inline-block font-bold underline">
                      {t.nav.security} →
                    </Link>
                  </Alert>
                ) : (
                  review.requiresStepUp2FA && (
                    <div className="space-y-1.5 rounded-lg border border-amber-300 bg-amber-50 p-4 dark:border-amber-800 dark:bg-amber-950/40">
                      <p className="text-sm font-bold text-amber-900 dark:text-amber-200">
                        {t.transfers.stepUpRequired}
                      </p>
                      <Label htmlFor="stepUpTotp">{t.transfers.stepUpCodeLabel}</Label>
                      <Input
                        id="stepUpTotp"
                        inputMode="numeric"
                        pattern="\d{6}"
                        maxLength={6}
                        required
                        value={totpCode}
                        onChange={(e) => setTotpCode(e.target.value)}
                        placeholder="123456"
                      />
                    </div>
                  )
                )}

                <div className="flex gap-3">
                  <Button
                    type="button"
                    variant="outline"
                    className="w-1/2"
                    onClick={() => setReview(null)}
                  >
                    {t.transfers.backEdit}
                  </Button>
                  <Button
                    type="submit"
                    className="w-1/2"
                    disabled={submitting || review.requires2FASetup}
                  >
                    {submitting ? '...' : t.transfers.confirmSend}
                  </Button>
                </div>
              </form>
            </CardContent>
          </Card>
        ) : (
          <Card>
            <CardContent className="pt-5">
              <form onSubmit={handleReview} className="space-y-4">
                <div className="space-y-1.5">
                  <Label htmlFor="fromAccount">{t.transfers.fromAccount}</Label>
                  <select
                    id="fromAccount"
                    value={fromAccountId}
                    onChange={(e) => setFromAccountId(e.target.value)}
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
                  <Label htmlFor="toIban">{t.transfers.recipientIban}</Label>
                  <Input
                    id="toIban"
                    required
                    value={toIban}
                    onChange={(e) => setToIban(e.target.value)}
                    placeholder="NL12 OIST 0000 0000 02"
                  />
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="transferAmount">{t.transfers.amount}</Label>
                  <Input
                    id="transferAmount"
                    inputMode="decimal"
                    required
                    value={amountInput}
                    onChange={(e) => setAmountInput(e.target.value)}
                    placeholder="125.00"
                  />
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="transferDesc">{t.transfers.description}</Label>
                  <Input
                    id="transferDesc"
                    required
                    maxLength={140}
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                    placeholder="Shared dinner invoice"
                  />
                </div>

                <Button type="submit" className="w-full" disabled={submitting || !fromAccountId}>
                  <ArrowLeftRight className="h-4 w-4" />
                  {submitting ? '...' : t.transfers.reviewAction}
                </Button>
              </form>
            </CardContent>
          </Card>
        )}
      </div>
    </AppShell>
  );
}
