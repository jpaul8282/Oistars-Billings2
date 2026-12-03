import { NextRequest, NextResponse } from 'next/server';
import { getCurrentAuth } from '@/lib/auth';
import { buildCorsHeaders } from '@/lib/security';

export async function GET(req: NextRequest) {
  const corsHeaders = buildCorsHeaders(req);
  const auth = await getCurrentAuth(req);
  if (!auth) {
    return NextResponse.json({ user: null }, { status: 401, headers: corsHeaders });
  }
  return NextResponse.json(
    {
      user: auth.user,
      session: {
        twoFactorVerified: auth.session.twoFactorVerified,
        lastStepUpAt: auth.session.lastStepUpAt,
        expiresAt: auth.session.expiresAt,
      },
    },
    { status: 200, headers: corsHeaders },
  );
}
