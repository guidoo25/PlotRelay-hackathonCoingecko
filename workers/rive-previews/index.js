// Separate route so the public thumbnail endpoint can never return a paid .riv.
export default {
  async fetch(request, env) {
    const path = new URL(request.url).pathname;
    if (!/^\/previews\/[a-z0-9][a-z0-9-]{1,63}\.png$/.test(path))
      return new Response('Not found', { status: 404 });
    if (!['GET', 'HEAD'].includes(request.method))
      return new Response(null, { status: 405, headers: { Allow: 'GET, HEAD' } });
    const key = path.slice(1);
    const object = await (request.method === 'HEAD' ? env.RIVES_BUCKET.head(key) : env.RIVES_BUCKET.get(key));
    if (!object || object.httpMetadata?.contentType !== 'image/png' || object.size > 2097152)
      return new Response('Not found', { status: 404 });
    const headers = {
      'Content-Type': 'image/png', 'Content-Length': String(object.size),
      'Cache-Control': 'public, max-age=300', ETag: object.httpEtag,
      'X-Content-Type-Options': 'nosniff', 'Access-Control-Allow-Origin': '*',
    };
    if (request.headers.get('If-None-Match') === object.httpEtag)
      return new Response(null, { status: 304, headers });
    return new Response(request.method === 'HEAD' ? null : object.body, { headers });
  },
};
