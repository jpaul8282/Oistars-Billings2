'use client';

import React, { useEffect } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { ArrowRight, Landmark, Lock, ShieldCheck } from 'lucide-react';
import { useApp } from '@/components/providers';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';

export default function HomePage() {
  const router = useRouter();
  const { user, session, loadingAuth, locale, setLocale, theme, toggleTheme, t } = useApp();

  useEffect(() => {
    if (!loadingAuth && user && (!user.totpEnabled || session?.twoFactorVerified)) {
      router.replace('/dashboard');
    }
  }, [loadingAuth, user, session, router]);

  return (
    <div className="min-h-screen bg-[var(--background)] text-[var(--foreground)]">
      <div className="border-b border-amber-300 bg-amber-100 px-4 py-2 text-center text-xs font-semibold text-amber-950 dark:border-amber-800 dark:bg-amber-950 dark:text-amber-100">
        {t.demoBanner}
      </div>

      <header className="mx-auto flex max-w-5xl items-center justify-between px-6 py-5">
        <div className="flex items-center gap-2.5 font-bold">
          <span className="flex h-10 w-10 items-center justify-center rounded-lg bg-[var(--primary)] text-white">
            <Landmark className="h-5 w-5" />
          </span>
          <span className="text-lg">{t.brandName}</span>
        </div>
        <div className="flex items-center gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={() => setLocale(locale === 'en' ? 'nl' : 'en')}
          >
            {locale === 'en' ? 'NL' : 'EN'}
          </Button>
          <Button variant="outline" size="sm" onClick={toggleTheme}>
            {theme === 'light' ? 'Dark' : 'Light'}
          </Button>
        </div>
      </header>

      <main className="mx-auto max-w-5xl px-6 py-10">
        <section className="space-y-6 rounded-2xl border border-[var(--border)] bg-[var(--card)] p-8 shadow-xs">
          <div className="inline-flex items-center gap-2 rounded-full border border-[var(--border)] bg-[var(--muted)] px-3 py-1 text-xs font-semibold">
            <ShieldCheck className="h-4 w-4 text-[var(--primary)]" />
            Double-Entry PostgreSQL Ledger + Stripe Test Mode
          </div>
          <h1 className="max-w-2xl text-3xl font-extrabold tracking-tight sm:text-4xl">
            {t.auth.loginSubtitle}
          </h1>
          <div className="flex flex-wrap gap-3">
            <Link href="/login">
              <Button size="lg">
                {t.auth.signIn}
                <ArrowRight className="h-4 w-4" />
              </Button>
            </Link>
            <Link href="/register">
              <Button variant="outline" size="lg">
                {t.auth.createAccount}
              </Button>
            </Link>
          </div>
        </section>

        <section className="mt-8 grid gap-4 md:grid-cols-3">
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2 text-base">
                <Lock className="h-4 w-4 text-[var(--primary)]" />
                PSD2-Style Step-Up 2FA
              </CardTitle>
              <CardDescription>
                Argon2id credentials, TOTP 2FA setup, and step-up checks on transfers above €500.
              </CardDescription>
            </CardHeader>
            <CardContent />
          </Card>
          <Card>
            <CardHeader>
              <CardTitle className="text-base">Atomic Double-Entry</CardTitle>
              <CardDescription>
                Every transaction uses integer minor units and row-level locks to prevent double
                spend.
              </CardDescription>
            </CardHeader>
            <CardContent />
          </Card>
          <Card>
            <CardHeader>
              <CardTitle className="text-base">Stripe Test Checkout</CardTitle>
              <CardDescription>
                iDEAL, card, and SEPA Direct Debit test top-ups settled strictly via verified
                webhooks.
              </CardDescription>
            </CardHeader>
            <CardContent />
          </Card>
        </section>
      </main>
    </div>
  );
}
