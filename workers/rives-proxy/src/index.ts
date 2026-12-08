interface Env {
  RIVES_BUCKET: R2Bucket;
  APP_CLIENT_TOKEN: string;
}

const ALLOWED_ORIGINS = new Set(['https://593ec.net', 'https://www.593ec.net']);
const VALID_KEY = /^[a-z0-9][a-z0-9-]{1,63}\.riv$/;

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

function isAuthorized(request: Request, env: Env): boolean {
  if (getAllowedOrigin(request)) return true;
  const token = request.headers.get('X-PlotRelay-Client');
  return Boolean(env.APP_CLIENT_TOKEN && token && token === env.APP_CLIENT_TOKEN);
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

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const allowedOrigin = getAllowedOrigin(request);

    if (request.method === 'OPTIONS') {
      if (!allowedOrigin) return new Response('Forbidden', { status: 403 });
      return new Response(null, { status: 204, headers: corsHeaders(allowedOrigin) });
    }

    if (request.method !== 'GET' && request.method !== 'HEAD') {
      return new Response('Method Not Allowed', { status: 405 });
    }

    if (!isAuthorized(request, env)) {
      return new Response('Forbidden', { status: 403 });
    }

    const url = new URL(request.url);
    const key = url.pathname.replace(/^\/+/, '');
    if (!VALID_KEY.test(key)) {
      return new Response('Not Found', { status: 404 });
    }

    const object = await env.RIVES_BUCKET.get(key);
    if (!object) {
      return new Response('Not Found', { status: 404 });
    }

    const headers = new Headers(corsHeaders(allowedOrigin));
    headers.set('Content-Type', 'application/octet-stream');
    headers.set('Cache-Control', 'public, max-age=900');
    headers.set('ETag', object.httpEtag);

    return new Response(request.method === 'HEAD' ? null : object.body, {
      status: 200,
      headers,
    });
  },
};
