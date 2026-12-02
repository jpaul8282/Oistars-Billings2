import crypto from 'crypto';
import https from 'https';

export interface IngCredentials {
  configured: boolean;
  clientId: string;
  clientSecret: string;
  baseUrl: string;
  mode: 'sandbox' | 'production' | 'unconfigured';
  iban: string;
  signingKeyPem: string;
  tlsCertPem: string;
  tlsKeyPem: string;
}

export function isValidIngCredential(value: string | undefined): boolean {
  return Boolean(value && value.trim().length > 0 && !value.includes('PLACEHOLDER'));
}

export function normalizeIban(iban: string | undefined): string {
  return (iban || 'NL43INGB0006372146').replace(/\s+/g, '').toUpperCase();
}

export function getIngCredentials(): IngCredentials {
  const clientId = (process.env.ING_CLIENT_ID || '').trim();
  const clientSecret = (process.env.ING_CLIENT_SECRET || '').trim();
  const baseUrl = (process.env.ING_API_BASE_URL || 'https://api.sandbox.ing.com')
    .trim()
    .replace(/\/+$/, '');
  const iban = normalizeIban(process.env.ING_IBAN);
  const signingKeyPem = (process.env.ING_SIGNING_KEY_PEM || '').replace(/\\n/g, '\n').trim();
  const tlsCertPem = (process.env.ING_TLS_CERT_PEM || '').replace(/\\n/g, '\n').trim();
  const tlsKeyPem = (process.env.ING_TLS_KEY_PEM || '').replace(/\\n/g, '\n').trim();
  const configured = isValidIngCredential(clientId) && isValidIngCredential(clientSecret);

  const validSigningKey = isValidIngCredential(signingKeyPem) && signingKeyPem.includes('BEGIN') ? signingKeyPem : '';
  const validTlsCert = isValidIngCredential(tlsCertPem) && tlsCertPem.includes('BEGIN CERTIFICATE') ? tlsCertPem : '';
  const validTlsKey =
    (isValidIngCredential(tlsKeyPem) && tlsKeyPem.includes('BEGIN') ? tlsKeyPem : '') || validSigningKey;

  return {
    configured,
    clientId,
    clientSecret,
    baseUrl,
    mode: !configured ? 'unconfigured' : baseUrl.includes('sandbox') ? 'sandbox' : 'production',
    iban,
    signingKeyPem: validSigningKey,
    tlsCertPem: validTlsCert,
    tlsKeyPem: validTlsKey,
  };
}

export function buildIngSignedHeaders(params: {
  method: string;
  reqPath: string;
  bodyString: string;
  creds: IngCredentials;
  accessToken?: string;
}): Record<string, string> {
  const { method, reqPath, bodyString, creds, accessToken } = params;
  const dateHeader = new Date().toUTCString();
  const digestHash = crypto.createHash('sha256').update(bodyString, 'utf8').digest('base64');
  const digestHeader = `SHA-256=${digestHash}`;

  const headers: Record<string, string> = {
    Accept: 'application/json',
    Date: dateHeader,
    Digest: digestHeader,
    'X-ING-Client-ID': creds.clientId,
  };

  if (accessToken) {
    headers.Authorization = `Bearer ${accessToken}`;
  } else {
    const basic = Buffer.from(`${creds.clientId}:${creds.clientSecret}`).toString('base64');
    headers.Authorization = `Basic ${basic}`;
  }

  if (creds.signingKeyPem) {
    const signingString = `(request-target): ${method.toLowerCase()} ${reqPath}\ndate: ${dateHeader}\ndigest: ${digestHeader}`;
    const signer = crypto.createSign('RSA-SHA256');
    signer.update(signingString);
    signer.end();
    const signatureB64 = signer.sign(creds.signingKeyPem, 'base64');
    headers.Signature = `keyId="${creds.clientId}",algorithm="rsa-sha256",headers="(request-target) date digest",signature="${signatureB64}"`;
  }

  return headers;
}

async function ingRawHttpCall(params: {
  url: string;
  method: string;
  headers: Record<string, string>;
  body?: string;
  creds: IngCredentials;
}): Promise<{ ok: boolean; status: number; text: string }> {
  const { url, method, headers, body = '', creds } = params;
  if (url.startsWith('https://') && creds.tlsCertPem && creds.tlsKeyPem) {
    return new Promise((resolve, reject) => {
      const target = new URL(url);
      const req = https.request(
        {
          hostname: target.hostname,
          port: target.port || 443,
          path: `${target.pathname}${target.search}`,
          method,
          headers,
          cert: creds.tlsCertPem,
          key: creds.tlsKeyPem,
        },
        (res) => {
          const chunks: Buffer[] = [];
          res.on('data', (d) => chunks.push(Buffer.isBuffer(d) ? d : Buffer.from(d)));
          res.on('end', () => {
            const text = Buffer.concat(chunks).toString('utf8');
            const status = res.statusCode || 500;
            resolve({
              ok: status >= 200 && status < 300,
              status,
              text,
            });
          });
        },
      );
      req.on('error', reject);
      if (body) req.write(body);
      req.end();
    });
  }

  const res = await fetch(url, {
    method,
    headers,
    ...(body ? { body } : {}),
  });
  return {
    ok: res.ok,
    status: res.status,
    text: await res.text(),
  };
}

export async function getIngOAuthToken(creds: IngCredentials): Promise<string> {
  const tokenPath = '/oauth2/token';
  const formBody = new URLSearchParams({
    grant_type: 'client_credentials',
    scope:
      'payment-accounts:balances:view payment-accounts:transactions:view payment-initiation:sepa-credit-transfers:create',
  }).toString();

  const headers = buildIngSignedHeaders({
    method: 'POST',
    reqPath: tokenPath,
    bodyString: formBody,
    creds,
  });
  headers['Content-Type'] = 'application/x-www-form-urlencoded';

  const res = await ingRawHttpCall({
    url: `${creds.baseUrl}${tokenPath}`,
    method: 'POST',
    headers,
    body: formBody,
    creds,
  });
  const text = res.text;
  let json: Record<string, unknown> = {};
  try {
    json = text ? (JSON.parse(text) as Record<string, unknown>) : {};
  } catch {
    json = { message: text };
  }

  if (!res.ok || typeof json.access_token !== 'string') {
    const msg =
      (typeof json.error_description === 'string' && json.error_description) ||
      (typeof json.message === 'string' && json.message) ||
      (typeof json.error === 'string' && json.error) ||
      `ING OAuth HTTP ${res.status}`;
    throw new Error(msg);
  }
  return json.access_token;
}

export async function ingApiRequest<T = Record<string, unknown>>(params: {
  method: 'GET' | 'POST';
  reqPath: string;
  bodyObj?: Record<string, unknown>;
  creds: IngCredentials;
  accessToken: string;
}): Promise<T> {
  const { method, reqPath, bodyObj, creds, accessToken } = params;
  const bodyString = bodyObj ? JSON.stringify(bodyObj) : '';
  const headers = buildIngSignedHeaders({
    method,
    reqPath,
    bodyString,
    creds,
    accessToken,
  });
  if (bodyObj) {
    headers['Content-Type'] = 'application/json';
  }

  const res = await ingRawHttpCall({
    url: `${creds.baseUrl}${reqPath}`,
    method,
    headers,
    body: bodyObj ? bodyString : '',
    creds,
  });
  const text = res.text;
  let json: Record<string, unknown> = {};
  try {
    json = text ? (JSON.parse(text) as Record<string, unknown>) : {};
  } catch {
    json = { raw: text };
  }

  if (!res.ok) {
    const msg =
      (typeof json.message === 'string' && json.message) ||
      (typeof json.error_description === 'string' && json.error_description) ||
      (typeof json.error === 'string' && json.error) ||
      `ING API HTTP ${res.status}`;
    throw new Error(msg);
  }

  return json as T;
}
