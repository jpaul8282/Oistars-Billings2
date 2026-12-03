import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { attachSessionCookie, createUserSession } from '@/lib/auth';
import { verifyPassword } from '@/lib/crypto';
import { prisma } from '@/lib/prisma';
import { checkRateLimit } from '@/lib/rate-limit';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const MAX_FAILED_ATTEMPTS = 5;
const LOCKOUT_MS = 15 * 60 * 1000;

const loginSchema = z.object({
  email: z.string().trim().email().max(254),
  password: z.string().min(1).max(128),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function POST(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const ip = getClientIp(req);
  const ipLimit = checkRateLimit(`auth:login:ip:${ip}`, 20, 15 * 60 * 1000);
  if (!ipLimit.allowed) {
    return NextResponse.json(
      { error: 'Too many login requests from this IP. Please try again later.' },
      {
        status: 429,
        headers: { ...corsHeaders, 'Retry-After': String(ipLimit.retryAfterSeconds) },
      },
    );
  }

  let body: unknown;
  try {
    body = await req.json();
  } catch {
    return NextResponse.json(
      { error: 'Invalid JSON payload.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const parsed = loginSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const email = parsed.data.email.toLowerCase();
  const user = await prisma.user.findUnique({
    where: { email },
  });

  if (!user || user.isSystem || user.deletedAt) {
    // Perform dummy hash verification to equalize response timing
    await verifyPassword(
      '$argon2id$v=19$m=65536,t=3,p=1$AAAAAAAAAAAAAAAAAAAAAA$AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA',
      parsed.data.password,
    );
    await writeAuditLog({
      action: 'AUTH_LOGIN_FAILED',
      entityType: 'User',
      metadata: { reason: 'unknown_email', email },
      ipAddress: ip,
    });
    return NextResponse.json(
      { error: 'Invalid email or password.' },
      { status: 401, headers: corsHeaders },
    );
  }

  const now = new Date();
  if (user.lockedUntil && user.lockedUntil > now) {
    const retryAfterSec = Math.ceil((user.lockedUntil.getTime() - now.getTime()) / 1000);
    await writeAuditLog({
      actorUserId: user.id,
      targetUserId: user.id,
      action: 'AUTH_LOGIN_BLOCKED_LOCKOUT',
      entityType: 'User',
      entityId: user.id,
      metadata: { lockedUntil: user.lockedUntil.toISOString() },
      ipAddress: ip,
    });
    return NextResponse.json(
      {
        error: `Account temporarily locked after repeated failed attempts. Try again in ${Math.ceil(retryAfterSec / 60)} minute(s).`,
      },
      { status: 423, headers: { ...corsHeaders, 'Retry-After': String(retryAfterSec) } },
    );
  }

  const passwordValid = await verifyPassword(user.passwordHash, parsed.data.password);
  if (!passwordValid) {
    const nextFailures = user.failedLoginAttempts + 1;
    const shouldLock = nextFailures >= MAX_FAILED_ATTEMPTS;
    const lockedUntil = shouldLock ? new Date(now.getTime() + LOCKOUT_MS) : null;

    await prisma.$transaction(async (tx) => {
      await tx.user.update({
        where: { id: user.id },
        data: {
          failedLoginAttempts: shouldLock ? MAX_FAILED_ATTEMPTS : nextFailures,
          lockedUntil,
        },
      });
      await writeAuditLog(
        {
          actorUserId: user.id,
          targetUserId: user.id,
          action: shouldLock ? 'AUTH_ACCOUNT_LOCKOUT' : 'AUTH_LOGIN_FAILED',
          entityType: 'User',
          entityId: user.id,
          metadata: { failedLoginAttempts: nextFailures, locked: shouldLock },
          ipAddress: ip,
        },
        tx,
      );
    });

    if (shouldLock) {
      return NextResponse.json(
        { error: 'Account locked for 15 minutes after 5 failed login attempts.' },
        { status: 423, headers: { ...corsHeaders, 'Retry-After': String(LOCKOUT_MS / 1000) } },
      );
    }

    return NextResponse.json(
      { error: 'Invalid email or password.' },
      { status: 401, headers: corsHeaders },
    );
  }

  if (user.isFrozen) {
    await writeAuditLog({
      actorUserId: user.id,
      targetUserId: user.id,
      action: 'AUTH_LOGIN_FROZEN_BLOCKED',
      entityType: 'User',
      entityId: user.id,
      ipAddress: ip,
    });
    return NextResponse.json(
      { error: 'Your account is frozen. Please contact support.' },
      { status: 403, headers: corsHeaders },
    );
  }

  await prisma.$transaction(async (tx) => {
    await tx.user.update({
      where: { id: user.id },
      data: { failedLoginAttempts: 0, lockedUntil: null },
    });
    await writeAuditLog(
      {
        actorUserId: user.id,
        targetUserId: user.id,
        action: 'AUTH_LOGIN_SUCCESS',
        entityType: 'User',
        entityId: user.id,
        metadata: { totpRequired: user.totpEnabled },
        ipAddress: ip,
      },
      tx,
    );
  });

  const session = await createUserSession({
    userId: user.id,
    twoFactorVerified: !user.totpEnabled,
    ipAddress: ip,
    userAgent: req.headers.get('user-agent') ?? undefined,
  });

  const response = NextResponse.json(
    {
      user: {
        id: user.id,
        email: user.email,
        fullName: user.fullName,
        role: user.role,
        preferredLocale: user.preferredLocale,
        theme: user.theme,
        totpEnabled: user.totpEnabled,
      },
      requiresTwoFactor: user.totpEnabled,
    },
    { status: 200, headers: corsHeaders },
  );
  attachSessionCookie(response, session.rawToken, session.expiresAt, req);
  return response;
}
