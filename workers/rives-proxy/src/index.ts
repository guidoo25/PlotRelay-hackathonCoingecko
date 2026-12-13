interface Env {
  RIVES_BUCKET: R2Bucket;
  CATALOG_API?: string;
  APP_CLIENT_TOKEN: string;
  AVATAR_UPLOAD_TOKEN?: string;
}

const ALLOWED_ORIGINS = new Set(['https://593ec.net', 'https://www.593ec.net']);
const VALID_RIV_KEY = /^[a-z0-9][a-z0-9-]{1,63}\.riv$/;
const VALID_AVATAR_KEY = /^avatars\/[a-zA-Z0-9_-]{4,128}\.(jpg|jpeg|png|webp)$/;

function getAllowedOrigin(request: Request): string | null {
  const origin = request.headers.get('Origin');
  if (origin && ALLOWED_ORIGINS.has(origin)) return origin;

  const referer = request.headers.get('Referer');
  if (referer) {
    try {
      const refOrigin = new URL(referer).origin;
      if (ALLOWED_ORIGINS.has(refOrigin)) return refOrigin;
    } catch {
      return null;
    }
  }
  return null;
}

function isAuthorizedClient(request: Request, env: Env): boolean {
  if (getAllowedOrigin(request)) return true;
  const token = request.headers.get('X-PlotRelay-Client');
  return Boolean(env.APP_CLIENT_TOKEN && token && token === env.APP_CLIENT_TOKEN);
}

function isAuthorizedAvatarWriter(request: Request, env: Env): boolean {
  const token = request.headers.get('X-PlotRelay-Client');
  // The Android client token is distributed with the APK and grants read access only.
  return Boolean(token && token !== env.APP_CLIENT_TOKEN && token === env.AVATAR_UPLOAD_TOKEN);
}

function corsHeaders(origin: string | null): Record<string, string> {
  return origin
    ? {
        'Access-Control-Allow-Origin': origin,
        'Access-Control-Allow-Methods': 'GET, HEAD, OPTIONS',
        'Access-Control-Allow-Headers': 'X-PlotRelay-Client',
        Vary: 'Origin',
      }
    : { Vary: 'Origin' };
}

function avatarContentType(key: string): string {
  if (key.endsWith('.png')) return 'image/png';
  if (key.endsWith('.webp')) return 'image/webp';
  return 'image/jpeg';
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const allowedOrigin = getAllowedOrigin(request);
    const url = new URL(request.url);
    const key = url.pathname.replace(/^\/+/, '');

    if (request.method === 'OPTIONS') {
      if (!allowedOrigin) return new Response('Forbidden', { status: 403 });
      return new Response(null, { status: 204, headers: corsHeaders(allowedOrigin) });
    }

    if (VALID_AVATAR_KEY.test(key)) {
      if (request.method === 'PUT') {
        if (!isAuthorizedAvatarWriter(request, env)) {
          return new Response('Forbidden', { status: 403 });
        }
        const contentType = request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase() || '';
        if (!['image/jpeg', 'image/png', 'image/webp'].includes(contentType)) {
          return new Response('Unsupported Media Type', { status: 415 });
        }
        const body = await request.arrayBuffer();
        if (body.byteLength === 0 || body.byteLength > 256 * 1024) {
          return new Response('Payload Too Large', { status: 413 });
        }
        await env.RIVES_BUCKET.put(key, body, {
          httpMetadata: {
            contentType,
            cacheControl: 'public, max-age=31536000, immutable',
          },
        });
        return Response.json({
          ok: true,
          key,
          url: `${url.origin}/${key}`,
        });
      }

      if (request.method === 'DELETE') {
        if (!isAuthorizedAvatarWriter(request, env)) {
          return new Response('Forbidden', { status: 403 });
        }
        await env.RIVES_BUCKET.delete(key);
        return Response.json({ ok: true, key });
      }

      if (request.method === 'GET' || request.method === 'HEAD') {
        const object = await env.RIVES_BUCKET.get(key);
        if (!object) {
          return new Response('Not Found', { status: 404 });
        }
        const headers = new Headers();
        headers.set('Content-Type', object.httpMetadata?.contentType || avatarContentType(key));
        headers.set('Cache-Control', 'public, max-age=31536000, immutable');
        headers.set('Cross-Origin-Resource-Policy', 'cross-origin');
        headers.set('Access-Control-Allow-Origin', '*');
        headers.set('ETag', object.httpEtag);
        return new Response(request.method === 'HEAD' ? null : object.body, {
          status: 200,
          headers,
        });
      }

      return new Response('Method Not Allowed', { status: 405 });
    }

    if (request.method !== 'GET' && request.method !== 'HEAD') {
      return new Response('Method Not Allowed', { status: 405 });
    }

    if (!isAuthorizedClient(request, env)) {
      return new Response('Forbidden', { status: 403 });
    }

    if (!VALID_RIV_KEY.test(key)) {
      return new Response('Not Found', { status: 404 });
    }

    // Never forward the app's login session. Only the short-lived file ticket is accepted.
    if (!env.CATALOG_API) return new Response('Access service not configured', { status: 503 });
    try {
      const access = await fetch(env.CATALOG_API + '/catalog-pass/files/' + key, {
        headers: { 'X-PlotRelay-Pass': request.headers.get('X-PlotRelay-Pass') || '' },
        redirect: 'error',
        signal: AbortSignal.timeout(4000),
      });
      if (!access.ok || (await access.json() as {allowed?: boolean}).allowed !== true) {
        return new Response('Access denied', { status: access.status === 403 ? 403 : 503 });
      }
    } catch {
      return new Response('Access unavailable', { status: 503 });
    }

    const object = await env.RIVES_BUCKET.get(key);
    if (!object) {
      return new Response('Not Found', { status: 404 });
    }

    const headers = new Headers(corsHeaders(allowedOrigin));
    headers.set('Content-Type', 'application/octet-stream');
    headers.set('Cache-Control', 'private, no-store');
    headers.set('ETag', object.httpEtag);

    return new Response(request.method === 'HEAD' ? null : object.body, {
      status: 200,
      headers,
    });
  },
};
