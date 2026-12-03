'use client';

import React, { useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { Landmark, Lock } from 'lucide-react';
import { useApp } from '@/components/providers';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Alert, Input, Label } from '@/components/ui/controls';
import { apiFetch } from '@/lib/utils';

export default function LoginPage() {
  const router = useRouter();
  const { locale, setLocale, t, refreshAuth } = useApp();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [step, setStep] = useState<'credentials' | '2fa'>('credentials');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleCredentialsSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const res = await apiFetch<{ requiresTwoFactor: boolean }>('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      });
      await refreshAuth();
      if (res.requiresTwoFactor) {
        setStep('2fa');
      } else {
        router.push('/dashboard');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Login failed.');
    } finally {
      setSubmitting(false);
    }
  }

  async function handle2faSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await apiFetch('/api/auth/2fa/verify', {
        method: 'POST',
        body: JSON.stringify({ code: totpCode }),
      });
      await refreshAuth();
      router.push('/dashboard');
    } catch (err) {
      setError(err instanceof Error ? err.message : '2FA verification failed.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="min-h-screen bg-[var(--background)] px-4 py-10">
      <div className="mx-auto max-w-md space-y-6">
        <div className="flex items-center justify-between">
          <Link href="/" className="flex items-center gap-2 font-bold">
            <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-[var(--primary)] text-white">
              <Landmark className="h-5 w-5" />
            </span>
            <span>{t.brandName}</span>
          </Link>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => setLocale(locale === 'en' ? 'nl' : 'en')}
          >
            {locale === 'en' ? 'NL' : 'EN'}
          </Button>
        </div>

        <Alert variant="warning">{t.demoBanner}</Alert>

        <Card>
          <CardHeader>
            <CardTitle>
              {step === 'credentials' ? t.auth.loginTitle : t.auth.twoFactorTitle}
            </CardTitle>
            <CardDescription>
              {step === 'credentials' ? t.auth.loginSubtitle : t.auth.twoFactorHint}
            </CardDescription>
          </CardHeader>
          <CardContent>
            {error && (
              <Alert variant="danger" className="mb-4">
                {error}
              </Alert>
            )}

            {step === 'credentials' ? (
              <form onSubmit={handleCredentialsSubmit} className="space-y-4">
                <div className="space-y-1.5">
                  <Label htmlFor="email">{t.auth.email}</Label>
                  <Input
                    id="email"
                    type="email"
                    autoComplete="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="sophie.vandenberg@demo.oistars.nl"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="password">{t.auth.password}</Label>
                  <Input
                    id="password"
                    type="password"
                    autoComplete="current-password"
                    required
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                  />
                </div>
                <Button type="submit" className="w-full" disabled={submitting}>
                  <Lock className="h-4 w-4" />
                  {submitting ? '...' : t.auth.signIn}
                </Button>
              </form>
            ) : (
              <form onSubmit={handle2faSubmit} className="space-y-4">
                <div className="space-y-1.5">
                  <Label htmlFor="totpCode">TOTP Code</Label>
                  <Input
                    id="totpCode"
                    inputMode="numeric"
                    pattern="\d{6}"
                    maxLength={6}
                    required
                    value={totpCode}
                    onChange={(e) => setTotpCode(e.target.value)}
                    placeholder="123456"
                  />
                </div>
                <Button type="submit" className="w-full" disabled={submitting}>
                  {submitting ? '...' : t.auth.verifyCode}
                </Button>
              </form>
            )}

            <p className="mt-4 text-center text-sm text-[var(--muted-foreground)]">
              {t.auth.noAccount}{' '}
              <Link href="/register" className="font-semibold text-[var(--primary)] underline">
                {t.auth.createAccount}
              </Link>
            </p>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
