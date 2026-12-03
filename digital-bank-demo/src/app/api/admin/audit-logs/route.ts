import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { requireAuth } from '@/lib/auth';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders } from '@/lib/security';

const querySchema = z.object({
  action: z.string().trim().max(80).optional(),
  page: z.coerce.number().int().min(1).default(1),
  pageSize: z.coerce.number().int().min(1).max(100).default(25),
});

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function GET(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const guard = await requireAuth(req, { requireAdmin: true, require2FA: true });
  if ('error' in guard) return guard.error;

  const url = new URL(req.url);
  const parsed = querySchema.safeParse(Object.fromEntries(url.searchParams.entries()));
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Invalid query parameters.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const { action, page, pageSize } = parsed.data;
  const where = action ? { action: { contains: action, mode: 'insensitive' as const } } : {};

  const [total, logs] = await Promise.all([
    prisma.auditLog.count({ where }),
    prisma.auditLog.findMany({
      where,
      orderBy: { createdAt: 'desc' },
      skip: (page - 1) * pageSize,
      take: pageSize,
      include: {
        actor: { select: { email: true, fullName: true, role: true } },
        target: { select: { email: true, fullName: true } },
      },
    }),
  ]);

  return NextResponse.json(
    {
      total,
      page,
      pageSize,
      logs: logs.map((l) => ({
        id: l.id,
        action: l.action,
        entityType: l.entityType,
        entityId: l.entityId,
        metadata: l.metadata,
        ipAddress: l.ipAddress,
        createdAt: l.createdAt.toISOString(),
        actor: l.actor,
        target: l.target,
      })),
    },
    { status: 200, headers: corsHeaders },
  );
}
