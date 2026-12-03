import { cookies } from 'next/headers';
import { NextRequest, NextResponse } from 'next/server';
import type { Role } from '@prisma/client';
import { generateSessionToken, hashSessionToken } from './crypto';
import { isProduction } from './env';
import { prisma } from './prisma';

export const SESSION_COOKIE_NAME = 'oistars_bank_session';
const SESSION_TTL_MS = 1000 * 60 * 60 * 24 * 7; // 7 days

export interface AuthenticatedContext {
  user: {
    id: string;
    email: string;
    fullName: string;
    role: Role;
    preferredLocale: string;
    theme: string;
    totpEnabled: boolean;
    isFrozen: boolean;
  };
  session: {
    id: string;
    twoFactorVerified: boolean;
    lastStepUpAt: Date | null;
    expiresAt: Date;
  };
}

export async function createUserSession(params: {
  userId: string;
  twoFactorVerified: boolean;
  ipAddress?: string;
  userAgent?: string;
}): Promise<{ rawToken: string; expiresAt: Date; sessionId: string }> {
  const rawToken = generateSessionToken();
  const tokenHash = hashSessionToken(rawToken);
  const expiresAt = new Date(Date.now() + SESSION_TTL_MS);

  const session = await prisma.session.create({
    data: {
      userId: params.userId,
      tokenHash,
      twoFactorVerified: params.twoFactorVerified,
      lastStepUpAt: null,
      ipAddress: params.ipAddress ?? null,
      userAgent: params.userAgent ?? null,
      expiresAt,
    },
  });

  return { rawToken, expiresAt, sessionId: session.id };
}

export function attachSessionCookie(
  response: NextResponse,
  rawToken: string,
  expiresAt: Date,
  req?: NextRequest,
): void {
  const proto =
    req?.headers.get('x-forwarded-proto') || (req?.url.startsWith('https:') ? 'https' : 'http');
  const secure = isProduction() || proto === 'https';

  response.cookies.set(SESSION_COOKIE_NAME, rawToken, {
    httpOnly: true,
    secure,
    sameSite: 'lax',
    path: '/',
    expires: expiresAt,
  });
}

export function clearSessionCookie(response: NextResponse): void {
  response.cookies.set(SESSION_COOKIE_NAME, '', {
    httpOnly: true,
    sameSite: 'lax',
    path: '/',
    maxAge: 0,
  });
}

export async function getCurrentAuth(req?: NextRequest): Promise<AuthenticatedContext | null> {
  const token = req
    ? req.cookies.get(SESSION_COOKIE_NAME)?.value
    : (await cookies()).get(SESSION_COOKIE_NAME)?.value;

  if (!token) return null;

  const tokenHash = hashSessionToken(token);
  const record = await prisma.session.findUnique({
    where: { tokenHash },
    include: {
      user: {
        select: {
          id: true,
          email: true,
          fullName: true,
          role: true,
          preferredLocale: true,
          theme: true,
          totpEnabled: true,
          isFrozen: true,
          isSystem: true,
          deletedAt: true,
        },
      },
    },
  });

  if (!record || record.expiresAt <= new Date() || record.user.deletedAt || record.user.isSystem) {
    return null;
  }

  return {
    user: {
      id: record.user.id,
      email: record.user.email,
      fullName: record.user.fullName,
      role: record.user.role,
      preferredLocale: record.user.preferredLocale,
      theme: record.user.theme,
      totpEnabled: record.user.totpEnabled,
      isFrozen: record.user.isFrozen,
    },
    session: {
      id: record.id,
      twoFactorVerified: record.twoFactorVerified,
      lastStepUpAt: record.lastStepUpAt,
      expiresAt: record.expiresAt,
    },
  };
}

export async function requireAuth(
  req: NextRequest,
  options: { requireAdmin?: boolean; require2FA?: boolean } = {},
): Promise<{ auth: AuthenticatedContext } | { error: NextResponse }> {
  const auth = await getCurrentAuth(req);
  if (!auth) {
    return { error: NextResponse.json({ error: 'Authentication required.' }, { status: 401 }) };
  }
  if (auth.user.isFrozen) {
    return {
      error: NextResponse.json({ error: 'Account is frozen. Contact support.' }, { status: 403 }),
    };
  }
  if (options.require2FA && auth.user.totpEnabled && !auth.session.twoFactorVerified) {
    return {
      error: NextResponse.json(
        { error: 'Two-factor authentication verification required.', code: 'TOTP_REQUIRED' },
        { status: 403 },
      ),
    };
  }
  if (options.requireAdmin && auth.user.role !== 'ADMIN') {
    return {
      error: NextResponse.json({ error: 'Administrator privileges required.' }, { status: 403 }),
    };
  }
  return { auth };
}
