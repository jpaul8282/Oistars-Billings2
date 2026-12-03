import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { writeAuditLog } from '@/lib/audit';
import { requireAuth } from '@/lib/auth';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

const freezeSchema = z.object({
  isFrozen: z.boolean(),
  reason: z.string().trim().max(200).optional(),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function PATCH(req: NextRequest, context: { params: Promise<{ id: string }> }) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const guard = await requireAuth(req, { requireAdmin: true, require2FA: true });
  if ('error' in guard) return guard.error;
  const { auth } = guard;
  const { id: targetUserId } = await context.params;

  if (targetUserId === auth.user.id) {
    return NextResponse.json(
      { error: 'Administrators cannot freeze their own active account.' },
      { status: 400, headers: corsHeaders },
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

  const parsed = freezeSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const target = await prisma.user.findUnique({
    where: { id: targetUserId },
    select: { id: true, email: true, isSystem: true, deletedAt: true },
  });

  if (!target || target.isSystem || target.deletedAt) {
    return NextResponse.json(
      { error: 'Target user account not found.' },
      { status: 404, headers: corsHeaders },
    );
  }

  const nextFrozen = parsed.data.isFrozen;
  const reason =
    parsed.data.reason || (nextFrozen ? 'Admin compliance freeze' : 'Admin account unfrozen');

  await prisma.$transaction(async (tx) => {
    await tx.user.update({
      where: { id: target.id },
      data: { isFrozen: nextFrozen },
    });

    await tx.bankAccount.updateMany({
      where: { userId: target.id },
      data: { status: nextFrozen ? 'FROZEN' : 'ACTIVE' },
    });

    if (nextFrozen) {
      await tx.session.deleteMany({
        where: { userId: target.id },
      });
    }

    await writeAuditLog(
      {
        actorUserId: auth.user.id,
        targetUserId: target.id,
        action: nextFrozen ? 'ADMIN_ACCOUNT_FROZEN' : 'ADMIN_ACCOUNT_UNFROZEN',
        entityType: 'User',
        entityId: target.id,
        metadata: { reason, targetEmail: target.email },
        ipAddress: getClientIp(req),
      },
      tx,
    );
  });

  return NextResponse.json(
    {
      userId: target.id,
      isFrozen: nextFrozen,
    },
    { status: 200, headers: corsHeaders },
  );
}
