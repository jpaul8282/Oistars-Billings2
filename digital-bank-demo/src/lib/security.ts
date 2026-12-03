import { NextRequest, NextResponse } from 'next/server';
import { getAppOrigin } from './env';

export function getClientIp(req: NextRequest): string {
  const forwarded = req.headers.get('x-forwarded-for');
  if (forwarded) {
    const first = forwarded.split(',')[0]?.trim();
    if (first) return first;
  }
  return req.headers.get('x-real-ip')?.trim() || '127.0.0.1';
}

export function buildCorsHeaders(req: NextRequest): Record<string, string> {
  const configuredOrigin = getAppOrigin();
  const origin = req.headers.get('origin');
  const allowedOrigin = origin && origin === configuredOrigin ? origin : configuredOrigin;
  return {
    'Access-Control-Allow-Origin': allowedOrigin,
    'Access-Control-Allow-Credentials': 'true',
    'Access-Control-Allow-Methods': 'GET, POST, PATCH, DELETE, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, X-CSRF-Token, X-Requested-With, Idempotency-Key',
    Vary: 'Origin',
  };
}

/**
 * Validates same-origin CSRF defenses on state-changing routes.
 * Requires Origin (or Referer) to match Host / X-Forwarded-Host / APP_ORIGIN.
 */
export function verifyCsrfAndOrigin(req: NextRequest): NextResponse | null {
  const method = req.method.toUpperCase();
  if (method === 'GET' || method === 'HEAD' || method === 'OPTIONS') {
    return null;
  }

  const origin = req.headers.get('origin');
  const host = req.headers.get('x-forwarded-host') || req.headers.get('host');
  const configuredOrigin = new URL(getAppOrigin()).origin;

  if (origin) {
    let originHost: string | null = null;
    try {
      originHost = new URL(origin).host;
    } catch {
      return NextResponse.json({ error: 'Invalid Origin header.' }, { status: 403 });
    }
    const matchesHost = Boolean(host && originHost === host);
    const matchesAppOrigin = origin === configuredOrigin;
    if (!matchesHost && !matchesAppOrigin) {
      return NextResponse.json({ error: 'CSRF origin check failed.' }, { status: 403 });
    }
    return null;
  }

  // Non-browser API clients (e.g. curl/tests) without Origin must supply X-Requested-With
  const requestedWith = req.headers.get('x-requested-with');
  const referer = req.headers.get('referer');
  if (referer) {
    try {
      const refUrl = new URL(referer);
      if ((host && refUrl.host === host) || refUrl.origin === configuredOrigin) {
        return null;
      }
    } catch {
      return NextResponse.json({ error: 'Invalid Referer header.' }, { status: 403 });
    }
  }

  if (requestedWith === 'XMLHttpRequest' || requestedWith === 'DigitalBankDemo') {
    return null;
  }

  return NextResponse.json(
    { error: 'Missing Origin or X-Requested-With header for state-changing request.' },
    { status: 403 },
  );
}
