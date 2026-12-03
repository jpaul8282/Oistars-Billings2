import crypto from 'node:crypto';
import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { attachSessionCookie, createUserSession } from '@/lib/auth';
import { hashPassword } from '@/lib/crypto';
import { generateDemoIban } from '@/lib/iban';
import { prisma } from '@/lib/prisma';
import { checkRateLimit } from '@/lib/rate-limit';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const registerSchema = z.object({
  email: z.string().trim().email().max(254),
  password: z
    .string()
    .min(12, 'Password must be at least 12 characters.')
    .max(128, 'Password cannot exceed 128 characters.'),
  fullName: z.string().trim().min(2).max(120),
  preferredLocale: z.enum(['en', 'nl']).optional().default('en'),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function POST(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const ip = getClientIp(req);
  const rl = checkRateLimit(`auth:register:${ip}`, 10, 15 * 60 * 1000);
  if (!rl.allowed) {
    return NextResponse.json(
      { error: 'Too many registration attempts. Please try again later.' },
      {
        status: 429,
        headers: { ...corsHeaders, 'Retry-After': String(rl.retryAfterSeconds) },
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

  const parsed = registerSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const email = parsed.data.email.toLowerCase();
  const existing = await prisma.user.findUnique({ where: { email }, select: { id: true } });
  if (existing) {
    return NextResponse.json(
      { error: 'An account with this email already exists.' },
      { status: 409, headers: corsHeaders },
    );
  }

  const passwordHash = await hashPassword(parsed.data.password);
  const iban = generateDemoIban('NL');
  const cardLast4 = String(crypto.randomInt(1000, 10000));
  const expiryYear = new Date().getUTCFullYear() + 4;
  const expiryMonth = new Date().getUTCMonth() + 1;

  const created = await prisma.$transaction(async (tx) => {
    const user = await tx.user.create({
      data: {
        email,
        passwordHash,
        fullName: parsed.data.fullName,
        role: 'CUSTOMER',
        preferredLocale: parsed.data.preferredLocale,
      },
      select: {
        id: true,
        email: true,
        fullName: true,
        role: true,
        preferredLocale: true,
        theme: true,
        totpEnabled: true,
      },
    });

    const account = await tx.bankAccount.create({
      data: {
        userId: user.id,
        iban,
        currency: 'EUR',
        balanceMinor: 0n,
        status: 'ACTIVE',
        isPrimary: true,
      },
    });

    await tx.virtualCard.create({
      data: {
        userId: user.id,
        accountId: account.id,
        last4: cardLast4,
        brand: 'VISA_DEMO',
        expiryMonth,
        expiryYear,
        isFrozen: false,
        monthlyLimitMinor: 250000n,
        spentThisMonthMinor: 0n,
      },
    });

    await writeAuditLog(
      {
        actorUserId: user.id,
        targetUserId: user.id,
        action: 'AUTH_REGISTERED',
        entityType: 'User',
        entityId: user.id,
        metadata: { iban, currency: 'EUR' },
        ipAddress: ip,
      },
      tx,
    );

    return { user, account };
  });

  const session = await createUserSession({
    userId: created.user.id,
    twoFactorVerified: true, // User has not enabled TOTP 2FA yet
    ipAddress: ip,
    userAgent: req.headers.get('user-agent') ?? undefined,
  });

  const response = NextResponse.json(
    {
      user: created.user,
      primaryAccount: {
        id: created.account.id,
        iban: created.account.iban,
        currency: created.account.currency,
        balanceMinor: created.account.balanceMinor.toString(),
      },
    },
    { status: 201, headers: corsHeaders },
  );
  attachSessionCookie(response, session.rawToken, session.expiresAt, req);
  return response;
}
