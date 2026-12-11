import type { NextFunction, Request, Response } from 'express';

type Bucket = { count: number; resetAt: number };

const WINDOW_MS = 60_000;
const buckets = new Map<string, Bucket>();

// Evict expired rate-limit entries every 5 minutes without keeping the event loop alive.
setInterval(() => {
  const now = Date.now();
  for (const [key, bucket] of buckets) {
    if (bucket.resetAt <= now) buckets.delete(key);
  }
}, 5 * 60_000).unref();

function extractClientIp(req: Request): string {
  const cf = req.headers['cf-connecting-ip'];
  if (typeof cf === 'string' && cf.trim()) return cf.trim();
  const realIp = req.headers['x-real-ip'];
  if (typeof realIp === 'string' && realIp.trim()) return realIp.trim();
  const forwarded = req.headers['x-forwarded-for'];
  if (typeof forwarded === 'string' && forwarded.trim()) {
    return forwarded.split(',')[0].trim();
  }
  return req.ip || req.socket.remoteAddress || 'unknown';
}

function consumeQuota(key: string, limit: number): { allowed: boolean; retryAfterSec: number; remaining: number } {
  const now = Date.now();
  const current = buckets.get(key);
  if (!current || current.resetAt <= now) {
    buckets.set(key, { count: 1, resetAt: now + WINDOW_MS });
    return { allowed: true, retryAfterSec: 60, remaining: Math.max(0, limit - 1) };
  }
  if (current.count >= limit) {
    const retryAfterSec = Math.max(1, Math.ceil((current.resetAt - now) / 1000));
    return { allowed: false, retryAfterSec, remaining: 0 };
  }
  current.count += 1;
  return {
    allowed: true,
    retryAfterSec: Math.max(1, Math.ceil((current.resetAt - now) / 1000)),
    remaining: Math.max(0, limit - current.count),
  };
}

function resolveLimit(path: string): { scope: string; limit: number } | null {
  if (
    path.startsWith('/api/texture-assets') ||
    path.startsWith('/api/visualization-assets') ||
    path.startsWith('/api/sticker-assets') ||
    path.startsWith('/api/balance-frames')
  ) {
    return null;
  }
  if (path === '/api/auth/guest') {
    return { scope: 'auth-guest', limit: Number(process.env.RATE_LIMIT_GUEST_RPM || 6) };
  }
  if (path === '/api/auth/challenge') {
    return { scope: 'auth-challenge', limit: Number(process.env.RATE_LIMIT_CHALLENGE_RPM || 15) };
  }
  if (path.startsWith('/api/market/search')) {
    return { scope: 'market-search', limit: Number(process.env.RATE_LIMIT_SEARCH_RPM || 60) };
  }
  if (
    path.startsWith('/api/market/wallets/') ||
    path.startsWith('/api/market/tokens/') ||
    path.startsWith('/api/market/pools/') ||
    path === '/api/market/pools' ||
    path === '/api/market/compare' ||
    path === '/api/market/rwas' ||
    path === '/api/market/news-flash'
  ) {
    return { scope: 'market-dynamic', limit: Number(process.env.RATE_LIMIT_MARKET_RPM || 240) };
  }
  if (path.startsWith('/api/')) {
    return { scope: 'api-global', limit: Number(process.env.RATE_LIMIT_GLOBAL_RPM || 400) };
  }
  return null;
}

export function apiProtectionMiddleware(req: Request, res: Response, next: NextFunction) {
  const path = req.path;
  const requiredKey = process.env.PLOTRELAY_APP_KEY?.trim();
  const isStaticAsset =
    path.startsWith('/api/texture-assets') ||
    path.startsWith('/api/visualization-assets') ||
    path.startsWith('/api/sticker-assets') ||
    path.startsWith('/api/balance-frames');

  if (requiredKey && path.startsWith('/api/market/') && !isStaticAsset) {
    const supplied = req.headers['x-plotrelay-client'];
    if (supplied !== requiredKey) {
      res.status(401).json({ statusCode: 401, message: 'Unauthorized client' });
      return;
    }
  }

  const rule = resolveLimit(path);
  if (!rule) {
    next();
    return;
  }

  const ip = extractClientIp(req);
  const verdict = consumeQuota(`${rule.scope}:${ip}`, rule.limit);
  res.setHeader('X-RateLimit-Limit', String(rule.limit));
  res.setHeader('X-RateLimit-Remaining', String(verdict.remaining));

  if (!verdict.allowed) {
    res.setHeader('Retry-After', String(verdict.retryAfterSec));
    res.status(429).json({
      statusCode: 429,
      message: 'Too many requests, please try again shortly.',
      retryAfter: verdict.retryAfterSec,
    });
    return;
  }

  next();
}
