'use client';

import React, { useState } from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import {
  ArrowLeftRight,
  CreditCard,
  History,
  Landmark,
  LayoutDashboard,
  LogOut,
  Menu,
  Moon,
  PlusCircle,
  ShieldCheck,
  ShieldAlert,
  Sun,
  X,
} from 'lucide-react';
import { useApp } from './providers';
import { Button } from './ui/button';
import { Skeleton } from './ui/controls';
import { apiFetch, cn } from '@/lib/utils';

export function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const { locale, setLocale, t, theme, toggleTheme, user, session, loadingAuth, refreshAuth } =
    useApp();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  async function handleLogout() {
    try {
      await apiFetch('/api/auth/logout', { method: 'POST' });
    } finally {
      await refreshAuth();
      router.push('/login');
    }
  }

  const navItems = [
    { href: '/dashboard', label: t.nav.dashboard, icon: LayoutDashboard },
    { href: '/transfers', label: t.nav.transfers, icon: ArrowLeftRight },
    { href: '/topup', label: t.nav.topup, icon: PlusCircle },
    { href: '/transactions', label: t.nav.history, icon: History },
    { href: '/cards', label: t.nav.cards, icon: CreditCard },
    { href: '/security', label: t.nav.security, icon: ShieldCheck },
    ...(user?.role === 'ADMIN' ? [{ href: '/admin', label: t.nav.admin, icon: ShieldAlert }] : []),
  ];

  if (loadingAuth) {
    return (
      <div className="min-h-screen bg-[var(--background)] p-6">
        <div className="mx-auto max-w-6xl space-y-4">
          <Skeleton className="h-12 w-full" />
          <div className="grid gap-4 md:grid-cols-3">
            <Skeleton className="h-32" />
            <Skeleton className="h-32" />
            <Skeleton className="h-32" />
          </div>
          <Skeleton className="h-64 w-full" />
        </div>
      </div>
    );
  }

  if (!user || (user.totpEnabled && !session?.twoFactorVerified)) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center gap-4 bg-[var(--background)] p-6 text-center">
        <p className="text-sm text-[var(--muted-foreground)]">
          {user
            ? 'Two-factor verification required.'
            : 'Please sign in to access your demo account.'}
        </p>
        <Button onClick={() => router.push('/login')}>{t.auth.signIn}</Button>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-[var(--background)] text-[var(--foreground)]">
      {/* Persistent Test Mode Banner */}
      <div
        role="region"
        aria-label="Demo environment notice"
        className="border-b border-amber-300 bg-amber-100 px-4 py-2 text-center text-xs font-semibold text-amber-950 dark:border-amber-800 dark:bg-amber-950 dark:text-amber-100"
      >
        {t.demoBanner}
      </div>

      {/* Top Mobile / Utility Bar */}
      <header className="sticky top-0 z-30 border-b border-[var(--border)] bg-[var(--card)]/95 backdrop-blur">
        <div className="mx-auto flex max-w-7xl items-center justify-between gap-3 px-4 py-3 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileMenuOpen((v) => !v)}
              aria-label="Toggle navigation menu"
              className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-lg border border-[var(--border)] md:hidden"
            >
              {mobileMenuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
            </button>
            <Link href="/dashboard" className="flex items-center gap-2.5 font-bold tracking-tight">
              <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-[var(--primary)] text-white">
                <Landmark className="h-5 w-5" />
              </span>
              <span className="text-base sm:text-lg">{t.brandName}</span>
            </Link>
          </div>

          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="outline"
              size="sm"
              aria-label="Switch language"
              onClick={() => setLocale(locale === 'en' ? 'nl' : 'en')}
            >
              {locale === 'en' ? 'NL' : 'EN'}
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              aria-label="Toggle dark or light theme"
              onClick={toggleTheme}
            >
              {theme === 'light' ? <Moon className="h-4 w-4" /> : <Sun className="h-4 w-4" />}
            </Button>
            <Button type="button" variant="ghost" size="sm" onClick={handleLogout}>
              <LogOut className="h-4 w-4" />
              <span className="hidden sm:inline">{t.nav.logout}</span>
            </Button>
          </div>
        </div>
      </header>

      <div className="mx-auto grid max-w-7xl grid-cols-1 gap-6 px-4 py-6 sm:px-6 md:grid-cols-[240px_1fr]">
        {/* Sidebar Navigation */}
        <aside className={cn('md:block', mobileMenuOpen ? 'block' : 'hidden')}>
          <nav
            aria-label="Main navigation"
            className="space-y-1.5 rounded-xl border border-[var(--border)] bg-[var(--card)] p-3"
          >
            <div className="mb-3 border-b border-[var(--border)] px-3 pb-3">
              <p className="truncate text-sm font-bold">{user.fullName}</p>
              <p className="truncate text-xs text-[var(--muted-foreground)]">{user.email}</p>
            </div>
            {navItems.map((item) => {
              const Icon = item.icon;
              const active = pathname === item.href;
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  onClick={() => setMobileMenuOpen(false)}
                  className={cn(
                    'flex min-h-11 items-center gap-3 rounded-lg px-3 py-2 text-sm font-semibold transition-colors',
                    active
                      ? 'bg-[var(--primary)] text-[var(--primary-foreground)]'
                      : 'text-[var(--foreground)] hover:bg-[var(--muted)]',
                  )}
                >
                  <Icon className="h-4 w-4 shrink-0" />
                  <span>{item.label}</span>
                </Link>
              );
            })}
          </nav>
        </aside>

        {/* Main View */}
        <main className="min-w-0 space-y-6">{children}</main>
      </div>
    </div>
  );
}
