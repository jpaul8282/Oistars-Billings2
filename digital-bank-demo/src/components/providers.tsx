'use client';

import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { Locale, messages } from '@/lib/i18n';
import { apiFetch } from '@/lib/utils';

export interface AuthUser {
  id: string;
  email: string;
  fullName: string;
  role: 'CUSTOMER' | 'ADMIN';
  preferredLocale: string;
  theme: string;
  totpEnabled: boolean;
  isFrozen: boolean;
}

export interface AuthSession {
  twoFactorVerified: boolean;
  lastStepUpAt: string | null;
  expiresAt: string;
}

interface AppContextValue {
  locale: Locale;
  t: (typeof messages)[Locale];
  theme: 'light' | 'dark';
  user: AuthUser | null;
  session: AuthSession | null;
  loadingAuth: boolean;
  setLocale: (locale: Locale) => void;
  toggleTheme: () => void;
  refreshAuth: () => Promise<AuthUser | null>;
}

const AppContext = createContext<AppContextValue | null>(null);

export function AppProviders({ children }: { children: React.ReactNode }) {
  const [locale, setLocaleState] = useState<Locale>('en');
  const [theme, setThemeState] = useState<'light' | 'dark'>('light');
  const [user, setUser] = useState<AuthUser | null>(null);
  const [session, setSession] = useState<AuthSession | null>(null);
  const [loadingAuth, setLoadingAuth] = useState(true);

  useEffect(() => {
    const root = document.documentElement;
    if (theme === 'dark') {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
  }, [theme]);

  const refreshAuth = useCallback(async (): Promise<AuthUser | null> => {
    try {
      const data = await apiFetch<{ user: AuthUser; session: AuthSession }>('/api/auth/me');
      setUser(data.user);
      setSession(data.session);
      if (data.user.preferredLocale === 'nl' || data.user.preferredLocale === 'en') {
        setLocaleState(data.user.preferredLocale);
      }
      if (data.user.theme === 'dark' || data.user.theme === 'light') {
        setThemeState(data.user.theme);
      }
      return data.user;
    } catch {
      setUser(null);
      setSession(null);
      return null;
    } finally {
      setLoadingAuth(false);
    }
  }, []);

  useEffect(() => {
    void refreshAuth();
  }, [refreshAuth]);

  const setLocale = useCallback(
    (next: Locale) => {
      setLocaleState(next);
      if (user) {
        void apiFetch('/api/account/preferences', {
          method: 'PATCH',
          body: JSON.stringify({ preferredLocale: next }),
        }).catch(() => {});
      }
    },
    [user],
  );

  const toggleTheme = useCallback(() => {
    const next = theme === 'light' ? 'dark' : 'light';
    setThemeState(next);
    if (user) {
      void apiFetch('/api/account/preferences', {
        method: 'PATCH',
        body: JSON.stringify({ theme: next }),
      }).catch(() => {});
    }
  }, [theme, user]);

  return (
    <AppContext.Provider
      value={{
        locale,
        t: messages[locale],
        theme,
        user,
        session,
        loadingAuth,
        setLocale,
        toggleTheme,
        refreshAuth,
      }}
    >
      {children}
    </AppContext.Provider>
  );
}

export function useApp() {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used inside AppProviders.');
  return ctx;
}
