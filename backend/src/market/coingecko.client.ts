import { BadGatewayException, HttpException, Injectable, ServiceUnavailableException } from '@nestjs/common';

type CacheEntry = { expiresAt: number; payload: unknown };

function ttlForPath(path: string): number {
  if (path.endsWith('/ohlcv/day')) return 15 * 60_000;
  if (path.startsWith('coins/list')) return 60 * 60 * 1000;
  if (path.includes('/info')) return 3 * 60 * 1000;
  if (path.startsWith('search/trending') || path.startsWith('rwas/markets') || path === 'news') {
    return 2 * 60 * 1000;
  }
  if (
    path.includes('pools/megafilter') ||
    path.endsWith('networks/solana/pools') ||
    path.startsWith('onchain/search/pools') ||
    path === 'simple/price'
  ) {
    return 45 * 1000;
  }
  return 30 * 1000;
}

@Injectable()
export class CoinGeckoClient {
  private readonly cache = new Map<string, CacheEntry>();
  private readonly inFlight = new Map<string, Promise<unknown>>();
  private minuteWindowStart = Date.now();
  private minuteCalls = 0;
  private dayKey = new Date().toISOString().slice(0, 10);
  private dailyCalls = 0;

  async get(path: string, query: Record<string, string> = {}) {
    return this.request('onchain/' + path, query);
  }
  async getV3(path: string, query: Record<string, string> = {}) {
    return this.request(path, query);
  }
  async simplePrice(ids: string, currency: string) {
    return this.request('simple/price', { ids, vs_currencies: currency, include_last_updated_at: 'true' });
  }

  stats() {
    return {
      cacheEntries: this.cache.size,
      inFlight: this.inFlight.size,
      minuteCalls: this.minuteCalls,
      dailyCalls: this.dailyCalls,
      dayKey: this.dayKey,
    };
  }

  private assertUpstreamBudget() {
    const now = Date.now();
    if (now - this.minuteWindowStart >= 60_000) {
      this.minuteWindowStart = now;
      this.minuteCalls = 0;
    }
    const today = new Date(now).toISOString().slice(0, 10);
    if (today !== this.dayKey) {
      this.dayKey = today;
      this.dailyCalls = 0;
    }
    const maxRpm = Number(process.env.COINGECKO_MAX_RPM || 120);
    const dailyCap = Number(process.env.COINGECKO_DAILY_CAP || 8000);
    if (this.minuteCalls >= maxRpm || this.dailyCalls >= dailyCap) {
      throw new HttpException('CoinGecko protection limit reached, serving cached data only', 429);
    }
    this.minuteCalls += 1;
    this.dailyCalls += 1;
  }

  private setCached(key: string, payload: unknown, ttlMs: number) {
    if (this.cache.size >= 2000) {
      const oldest = this.cache.keys().next().value;
      if (oldest) this.cache.delete(oldest);
    }
    this.cache.set(key, { expiresAt: Date.now() + ttlMs, payload });
  }

  private async request(path: string, query: Record<string, string>): Promise<any> {
    const sortedParams = new URLSearchParams(
      Object.entries(query).sort(([a], [b]) => a.localeCompare(b)),
    ).toString();
    const cacheKey = `${path}?${sortedParams}`;
    const hit = this.cache.get(cacheKey);
    if (hit && hit.expiresAt > Date.now()) {
      return hit.payload;
    }

    const pending = this.inFlight.get(cacheKey);
    if (pending) {
      return pending;
    }

    const key = process.env.COINGECKO_API_KEY;
    if (!key) throw new ServiceUnavailableException('CoinGecko key is missing');
    this.assertUpstreamBudget();
    const demo = process.env.COINGECKO_PLAN === 'demo';
    const url = new URL('/api/v3/' + path, demo ? 'https://api.coingecko.com' : 'https://pro-api.coingecko.com');
    url.search = sortedParams;

    let run!: Promise<unknown>;
    run = (async () => {
      await Promise.resolve();
      try {
        const response = await fetch(url, {
          headers: { [demo ? 'x-cg-demo-api-key' : 'x-cg-pro-api-key']: key },
          signal: AbortSignal.timeout(8000),
        });
        if (response.status === 429) throw new HttpException('CoinGecko rate limit', 429);
        if (response.status === 404) throw new HttpException('Pool not found', 404);
        if (!response.ok) throw new BadGatewayException('CoinGecko request failed');
        const json = await response.json();
        this.setCached(cacheKey, json, ttlForPath(path));
        return json;
      } catch (error) {
        if (error instanceof HttpException) throw error;
        throw new BadGatewayException('CoinGecko unavailable');
      } finally {
        if (this.inFlight.get(cacheKey) === run) {
          this.inFlight.delete(cacheKey);
        }
      }
    })();

    this.inFlight.set(cacheKey, run);
    return run;
  }
}
