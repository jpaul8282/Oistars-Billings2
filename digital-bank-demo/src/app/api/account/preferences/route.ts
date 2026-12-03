import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { requireAuth } from '@/lib/auth';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders, verifyCsrfAndOrigin } from '@/lib/security';

const prefSchema = z
  .object({
    preferredLocale: z.enum(['en', 'nl']).optional(),
    theme: z.enum(['light', 'dark']).optional(),
  })
  .refine((data) => data.preferredLocale !== undefined || data.theme !== undefined, {
    message: 'Provide preferredLocale or theme to update.',
  });

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function PATCH(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const guard = await requireAuth(req);
  if ('error' in guard) return guard.error;
  const { auth } = guard;

  let body: unknown;
  try {
    body = await req.json();
  } catch {
    return NextResponse.json(
      { error: 'Invalid JSON payload.' },
      { status: 400, headers: corsHeaders },
    );
  }

  const parsed = prefSchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { error: 'Validation failed.', details: parsed.error.flatten().fieldErrors },
      { status: 400, headers: corsHeaders },
    );
  }

  const updated = await prisma.user.update({
    where: { id: auth.user.id },
    data: {
      preferredLocale: parsed.data.preferredLocale ?? auth.user.preferredLocale,
      theme: parsed.data.theme ?? auth.user.theme,
    },
    select: {
      id: true,
      preferredLocale: true,
      theme: true,
    },
  });

  return NextResponse.json({ preferences: updated }, { status: 200, headers: corsHeaders });
}
