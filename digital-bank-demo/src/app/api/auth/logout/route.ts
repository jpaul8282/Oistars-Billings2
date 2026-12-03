import { NextRequest, NextResponse } from 'next/server';
import { writeAuditLog } from '@/lib/audit';
import { clearSessionCookie, getCurrentAuth, SESSION_COOKIE_NAME } from '@/lib/auth';
import { hashSessionToken } from '@/lib/crypto';
import { prisma } from '@/lib/prisma';
import { buildCorsHeaders, getClientIp, verifyCsrfAndOrigin } from '@/lib/security';

export async function OPTIONS(req: NextRequest) {
  return new NextResponse(null, { status: 204, headers: buildCorsHeaders(req) });
}

export async function POST(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const csrfError = verifyCsrfAndOrigin(req);
  if (csrfError) return csrfError;

  const auth = await getCurrentAuth(req);
  const rawToken = req.cookies.get(SESSION_COOKIE_NAME)?.value;

  if (rawToken) {
    await prisma.session.deleteMany({
      where: { tokenHash: hashSessionToken(rawToken) },
    });
  }

  if (auth) {
    await writeAuditLog({
      actorUserId: auth.user.id,
      targetUserId: auth.user.id,
      action: 'AUTH_LOGOUT',
      entityType: 'Session',
      entityId: auth.session.id,
      ipAddress: getClientIp(req),
    });
  }

  const response = NextResponse.json({ success: true }, { status: 200, headers: corsHeaders });
  clearSessionCookie(response);
  return response;
}
