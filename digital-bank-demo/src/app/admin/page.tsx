'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { Lock, Search, ShieldAlert, Unlock } from 'lucide-react';
import { AppShell } from '@/components/app-shell';
import { useApp } from '@/components/providers';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Alert, Badge, Input, Skeleton } from '@/components/ui/controls';
import { CurrencyCode, formatIbanSpaces, formatMinorForDisplay } from '@/lib/client-money';
import { apiFetch } from '@/lib/utils';

interface AdminUserRow {
  id: string;
  email: string;
  fullName: string;
  role: 'CUSTOMER' | 'ADMIN';
  isFrozen: boolean;
  totpEnabled: boolean;
  failedLoginAttempts: number;
  createdAt: string;
  accounts: Array<{
    id: string;
    iban: string;
    currency: CurrencyCode;
    balanceMinor: string;
    status: string;
  }>;
}

interface FlaggedTxRow {
  id: string;
  type: string;
  status: string;
  currency: CurrencyCode;
  amountMinor: string;
  description: string;
  flaggedReason: string | null;
  createdAt: string;
  from: {
    iban: string;
    userId: string;
    fullName: string;
    email: string;
    isFrozen: boolean;
  } | null;
  to: {
    iban: string;
    userId: string;
    fullName: string;
    email: string;
  } | null;
}

interface AuditLogRow {
  id: string;
  action: string;
  entityType: string;
  entityId: string | null;
  metadata: Record<string, unknown>;
  ipAddress: string | null;
  createdAt: string;
  actor: { email: string; fullName: string; role: string } | null;
  target: { email: string; fullName: string } | null;
}

export default function AdminPage() {
  const { user, locale } = useApp();

  const [tab, setTab] = useState<'users' | 'flagged' | 'audit'>('users');
  const [userSearch, setUserSearch] = useState('');
  const [actionFilter, setActionFilter] = useState('');

  const [users, setUsers] = useState<AdminUserRow[]>([]);
  const [flagged, setFlagged] = useState<FlaggedTxRow[]>([]);
  const [logs, setLogs] = useState<AuditLogRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const loadAll = useCallback(async () => {
    if (user?.role !== 'ADMIN') return;
    setLoading(true);
    setError(null);
    try {
      const [uRes, fRes, aRes] = await Promise.all([
        apiFetch<{ users: AdminUserRow[] }>(
          `/api/admin/users?q=${encodeURIComponent(userSearch.trim())}`,
        ),
        apiFetch<{ transactions: FlaggedTxRow[] }>('/api/admin/flagged'),
        apiFetch<{ logs: AuditLogRow[] }>(
          `/api/admin/audit-logs?action=${encodeURIComponent(actionFilter.trim())}`,
        ),
      ]);
      setUsers(uRes.users);
      setFlagged(fRes.transactions);
      setLogs(aRes.logs);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load admin console data.');
    } finally {
      setLoading(false);
    }
  }, [user?.role, userSearch, actionFilter]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  async function toggleUserFreeze(targetUserId: string, nextFrozen: boolean) {
    setError(null);
    setNotice(null);
    setBusyId(targetUserId);
    try {
      await apiFetch(`/api/admin/users/${targetUserId}/freeze`, {
        method: 'PATCH',
        body: JSON.stringify({
          isFrozen: nextFrozen,
          reason: nextFrozen ? 'Frozen via Admin Compliance Console' : 'Unfrozen via Admin Console',
        }),
      });
      setNotice(nextFrozen ? 'Account frozen and active sessions revoked.' : 'Account unfrozen.');
      await loadAll();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to update freeze status.');
    } finally {
      setBusyId(null);
    }
  }

  return (
    <AppShell>
      {user?.role !== 'ADMIN' ? (
        <Alert variant="danger">
          Access denied: Administrator privileges are required to view this console.
        </Alert>
      ) : (
        <div className="space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h1 className="flex items-center gap-2 text-2xl font-extrabold tracking-tight">
                <ShieldAlert className="h-6 w-6 text-[var(--primary)]" />
                Admin Compliance Console
              </h1>
              <p className="mt-1 text-sm text-[var(--muted-foreground)]">
                Manage customer account freezes, inspect flagged transfers, and review audit logs.
              </p>
            </div>

            <div className="flex flex-wrap gap-2">
              <Button
                variant={tab === 'users' ? 'default' : 'outline'}
                onClick={() => setTab('users')}
              >
                Users ({users.length})
              </Button>
              <Button
                variant={tab === 'flagged' ? 'default' : 'outline'}
                onClick={() => setTab('flagged')}
              >
                Flagged ({flagged.length})
              </Button>
              <Button
                variant={tab === 'audit' ? 'default' : 'outline'}
                onClick={() => setTab('audit')}
              >
                Audit Log ({logs.length})
              </Button>
            </div>
          </div>

          {error && <Alert variant="danger">{error}</Alert>}
          {notice && <Alert variant="success">{notice}</Alert>}

          {loading ? (
            <Skeleton className="h-64 w-full" />
          ) : tab === 'users' ? (
            <Card>
              <CardHeader>
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <CardTitle className="text-base">Customer & Admin Directory</CardTitle>
                    <CardDescription>
                      Freezing a user locks login, freezes all sub-accounts, and terminates active
                      sessions.
                    </CardDescription>
                  </div>
                  <div className="relative w-full sm:w-64">
                    <Search className="pointer-events-none absolute left-3 top-3.5 h-4 w-4 text-[var(--muted-foreground)]" />
                    <Input
                      className="pl-9"
                      placeholder="Filter name or email..."
                      value={userSearch}
                      onChange={(e) => setUserSearch(e.target.value)}
                    />
                  </div>
                </div>
              </CardHeader>
              <CardContent>
                <div className="divide-y divide-[var(--border)]">
                  {users.map((u) => (
                    <div
                      key={u.id}
                      className="flex flex-wrap items-center justify-between gap-4 py-4"
                    >
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-bold">{u.fullName}</span>
                          <Badge variant={u.role === 'ADMIN' ? 'warning' : 'default'}>
                            {u.role}
                          </Badge>
                          <Badge variant={u.isFrozen ? 'danger' : 'success'}>
                            {u.isFrozen ? 'FROZEN' : 'ACTIVE'}
                          </Badge>
                          {u.totpEnabled && <Badge variant="outline">2FA ON</Badge>}
                        </div>
                        <p className="text-xs text-[var(--muted-foreground)]">{u.email}</p>
                        <div className="flex flex-wrap gap-3 pt-1 text-xs">
                          {u.accounts.map((a) => (
                            <span key={a.id} className="font-mono">
                              {formatIbanSpaces(a.iban)}:{' '}
                              <strong>
                                {formatMinorForDisplay(a.balanceMinor, a.currency, locale)}
                              </strong>
                            </span>
                          ))}
                        </div>
                      </div>

                      {u.id !== user.id && (
                        <Button
                          variant={u.isFrozen ? 'outline' : 'destructive'}
                          size="sm"
                          disabled={busyId === u.id}
                          onClick={() => toggleUserFreeze(u.id, !u.isFrozen)}
                        >
                          {u.isFrozen ? (
                            <>
                              <Unlock className="h-4 w-4" />
                              Unfreeze
                            </>
                          ) : (
                            <>
                              <Lock className="h-4 w-4" />
                              Freeze Account
                            </>
                          )}
                        </Button>
                      )}
                    </div>
                  ))}
                </div>
              </CardContent>
            </Card>
          ) : tab === 'flagged' ? (
            <Card>
              <CardHeader>
                <CardTitle className="text-base">Flagged Transactions Queue</CardTitle>
                <CardDescription>
                  Automatically triggered on transfers &gt; €5,000 or more than 5 transfers within
                  10 minutes.
                </CardDescription>
              </CardHeader>
              <CardContent>
                {flagged.length === 0 ? (
                  <p className="py-8 text-center text-sm text-[var(--muted-foreground)]">
                    No flagged transactions recorded.
                  </p>
                ) : (
                  <div className="divide-y divide-[var(--border)]">
                    {flagged.map((tx) => (
                      <div
                        key={tx.id}
                        className="flex flex-wrap items-center justify-between gap-4 py-4"
                      >
                        <div className="space-y-1">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-bold">
                              {formatMinorForDisplay(tx.amountMinor, tx.currency, locale)}
                            </span>
                            <Badge variant="warning">{tx.flaggedReason || 'FLAGGED'}</Badge>
                            <span className="text-xs text-[var(--muted-foreground)]">
                              {new Date(tx.createdAt).toLocaleString()}
                            </span>
                          </div>
                          <p className="text-sm">{tx.description}</p>
                          <p className="text-xs text-[var(--muted-foreground)]">
                            From: {tx.from?.fullName} ({tx.from?.email}) → To: {tx.to?.fullName} (
                            {tx.to ? formatIbanSpaces(tx.to.iban) : 'N/A'})
                          </p>
                        </div>

                        {tx.from && tx.from.userId !== user.id && !tx.from.isFrozen && (
                          <Button
                            variant="destructive"
                            size="sm"
                            disabled={busyId === tx.from.userId}
                            onClick={() => toggleUserFreeze(tx.from!.userId, true)}
                          >
                            <Lock className="h-4 w-4" />
                            Freeze Sender
                          </Button>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </CardContent>
            </Card>
          ) : (
            <Card>
              <CardHeader>
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <CardTitle className="text-base">Immutable Audit Log</CardTitle>
                    <CardDescription>
                      Security-relevant events across logins, 2FA, transfers, card updates, and
                      admin actions.
                    </CardDescription>
                  </div>
                  <Input
                    className="w-full sm:w-64"
                    placeholder="Filter action (e.g. TRANSFER)..."
                    value={actionFilter}
                    onChange={(e) => setActionFilter(e.target.value)}
                  />
                </div>
              </CardHeader>
              <CardContent>
                <div className="overflow-x-auto">
                  <table className="w-full border-collapse text-left text-xs">
                    <thead>
                      <tr className="border-b border-[var(--border)] uppercase text-[var(--muted-foreground)]">
                        <th className="py-2 pr-4">Time</th>
                        <th className="py-2 pr-4">Action</th>
                        <th className="py-2 pr-4">Actor</th>
                        <th className="py-2 pr-4">Target</th>
                        <th className="py-2 pr-4">IP</th>
                        <th className="py-2">Metadata</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-[var(--border)]">
                      {logs.map((l) => (
                        <tr key={l.id}>
                          <td className="whitespace-nowrap py-2.5 pr-4">
                            {new Date(l.createdAt).toLocaleString()}
                          </td>
                          <td className="whitespace-nowrap py-2.5 pr-4 font-mono font-bold">
                            {l.action}
                          </td>
                          <td className="py-2.5 pr-4">{l.actor?.email ?? 'System / Anonymous'}</td>
                          <td className="py-2.5 pr-4">{l.target?.email ?? '—'}</td>
                          <td className="whitespace-nowrap py-2.5 pr-4 font-mono">
                            {l.ipAddress ?? '—'}
                          </td>
                          <td className="max-w-xs truncate py-2.5 font-mono text-[11px] text-[var(--muted-foreground)]">
                            {JSON.stringify(l.metadata)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </CardContent>
            </Card>
          )}
        </div>
      )}
    </AppShell>
  );
}
