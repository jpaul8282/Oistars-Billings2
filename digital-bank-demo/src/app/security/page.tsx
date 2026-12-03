'use client';

import React, { useState } from 'react';
import { useRouter } from 'next/navigation';
import { Download, ShieldCheck, Trash2 } from 'lucide-react';
import { AppShell } from '@/components/app-shell';
import { useApp } from '@/components/providers';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Alert, Badge, Input, Label } from '@/components/ui/controls';
import { apiFetch } from '@/lib/utils';

export default function SecurityPage() {
  const router = useRouter();
  const { user, t, refreshAuth } = useApp();

  const [qrDataUrl, setQrDataUrl] = useState<string | null>(null);
  const [manualSecret, setManualSecret] = useState<string | null>(null);
  const [verifyCode, setVerifyCode] = useState('');
  const [deletePassword, setDeletePassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function handleSetup2FA() {
    setError(null);
    setMessage(null);
    setBusy(true);
    try {
      const res = await apiFetch<{ qrDataUrl: string; manualSecret: string }>(
        '/api/auth/2fa/setup',
        { method: 'POST' },
      );
      setQrDataUrl(res.qrDataUrl);
      setManualSecret(res.manualSecret);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to initialize 2FA setup.');
    } finally {
      setBusy(false);
    }
  }

  async function handleVerify2FA(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setMessage(null);
    setBusy(true);
    try {
      await apiFetch('/api/auth/2fa/verify', {
        method: 'POST',
        body: JSON.stringify({ code: verifyCode }),
      });
      setQrDataUrl(null);
      setManualSecret(null);
      setVerifyCode('');
      await refreshAuth();
      setMessage('Two-Factor Authentication enabled and verified.');
    } catch (err) {
      setError(err instanceof Error ? err.message : '2FA verification failed.');
    } finally {
      setBusy(false);
    }
  }

  async function handleDeleteAccount(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      await apiFetch('/api/account/delete', {
        method: 'POST',
        body: JSON.stringify({ password: deletePassword }),
      });
      await refreshAuth();
      router.push('/login');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Account anonymization failed.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      <div className="mx-auto max-w-2xl space-y-6">
        <h1 className="text-2xl font-extrabold tracking-tight">{t.security.title}</h1>

        {error && <Alert variant="danger">{error}</Alert>}
        {message && <Alert variant="success">{message}</Alert>}

        <Card>
          <CardHeader>
            <div className="flex items-center justify-between gap-2">
              <CardTitle className="flex items-center gap-2 text-base">
                <ShieldCheck className="h-4 w-4 text-[var(--primary)]" />
                {t.security.totpHeading}
              </CardTitle>
              <Badge variant={user?.totpEnabled ? 'success' : 'warning'}>
                {user?.totpEnabled ? 'ENABLED' : 'OFF'}
              </Badge>
            </div>
            <CardDescription>
              {user?.totpEnabled ? t.security.totpActive : t.security.totpInactive}
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <Button type="button" variant="outline" disabled={busy} onClick={handleSetup2FA}>
              {t.security.setup2fa}
            </Button>

            {qrDataUrl && (
              <div className="space-y-4 rounded-xl border border-[var(--border)] bg-[var(--muted)] p-4">
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img
                  src={qrDataUrl}
                  alt="TOTP 2FA QR code"
                  className="mx-auto h-44 w-44 rounded-lg bg-white p-2"
                />
                {manualSecret && (
                  <p className="break-all text-center font-mono text-xs">
                    {t.security.manualKey}: <strong>{manualSecret}</strong>
                  </p>
                )}
                <form onSubmit={handleVerify2FA} className="flex flex-wrap items-end gap-2">
                  <div className="flex-1 space-y-1">
                    <Label htmlFor="setupVerifyCode">Enter 6-digit code to activate</Label>
                    <Input
                      id="setupVerifyCode"
                      inputMode="numeric"
                      pattern="\d{6}"
                      maxLength={6}
                      required
                      value={verifyCode}
                      onChange={(e) => setVerifyCode(e.target.value)}
                      placeholder="123456"
                    />
                  </div>
                  <Button type="submit" disabled={busy}>
                    {t.auth.verifyCode}
                  </Button>
                </form>
              </div>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle className="text-base">{t.security.gdprHeading}</CardTitle>
            <CardDescription>{t.security.deleteWarning}</CardDescription>
          </CardHeader>
          <CardContent className="space-y-6">
            <a href="/api/account/export" className="inline-block">
              <Button variant="outline">
                <Download className="h-4 w-4" />
                {t.security.exportData}
              </Button>
            </a>

            <form
              onSubmit={handleDeleteAccount}
              className="space-y-3 border-t border-[var(--border)] pt-4"
            >
              <h3 className="text-sm font-bold text-[var(--danger)]">{t.security.deleteHeading}</h3>
              <div className="space-y-1.5">
                <Label htmlFor="deleteConfirmPassword">Confirm password</Label>
                <Input
                  id="deleteConfirmPassword"
                  type="password"
                  required
                  value={deletePassword}
                  onChange={(e) => setDeletePassword(e.target.value)}
                />
              </div>
              <Button type="submit" variant="destructive" disabled={busy}>
                <Trash2 className="h-4 w-4" />
                {t.security.deleteButton}
              </Button>
            </form>
          </CardContent>
        </Card>
      </div>
    </AppShell>
  );
}
