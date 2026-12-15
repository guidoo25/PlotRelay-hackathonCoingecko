import { Injectable } from '@nestjs/common';
import { CoinGeckoClient } from './coingecko.client';

type VaultIssuerSpec = {
  symbol: string;
  issuer: string;
  chain: string;
  network: 'solana' | 'eth' | 'base';
  poolAddress: string;
  mintAddress: string;
  fallbackImage: string | null;
};

type DynamicStockEntry = {
  underlying: string;
  symbol: string;
  mintAddress: string;
  imageUrl: string | null;
};

const SOLANA_MINT_RE = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;
const PREFERRED_STOCKS = ['NVDAX', 'TSLAX', 'GOOGLX', 'MSTRX', 'AAPLX', 'AMZNX', 'METAX', 'COINX'];

const COMPACT_USD = new Intl.NumberFormat('en-US', {
  style: 'currency',
  currency: 'USD',
  notation: 'compact',
  maximumFractionDigits: 2,
});

const MONTH_NAMES = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];

function formatAgeTag(isoTimestamp: string | null): { text: string; staleMinutes: number | null; isStale: boolean } {
  if (!isoTimestamp) return { text: 'LIVE', staleMinutes: 0, isStale: false };
  const ts = Date.parse(isoTimestamp);
  if (!Number.isFinite(ts)) return { text: 'LIVE', staleMinutes: 0, isStale: false };
  const diffMin = Math.max(0, Math.floor((Date.now() - ts) / 60_000));
  if (diffMin >= 60) {
    const hrs = Math.floor(diffMin / 60);
    return { text: `${hrs}h STALE`, staleMinutes: diffMin, isStale: true };
  }
  if (diffMin >= 15) {
    return { text: `${diffMin}m STALE`, staleMinutes: diffMin, isStale: true };
  }
  return { text: `${Math.max(1, diffMin)}m AGO`, staleMinutes: diffMin, isStale: false };
}

function median(values: number[]): number | null {
  if (values.length === 0) return null;
  const sorted = [...values].sort((a, b) => a - b);
  const mid = Math.floor(sorted.length / 2);
  return sorted.length % 2 === 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
}

function cleanUnderlyingSymbol(symbol?: string): string {
  return (symbol ?? '').trim().toUpperCase().replace(/(X|ON|C)$/i, '');
}

function inferIssuerLabel(symbol: string, network: 'solana' | 'eth' | 'base'): string {
  if (/x$/i.test(symbol)) return 'xStocks';
  if (/on$/i.test(symbol)) return 'Ondo';
  return network === 'solana' ? 'Solana' : network === 'eth' ? 'Ethereum' : 'Base';
}

function matchesUnderlyingSymbol(poolBaseSymbol: string, underlying: string): boolean {
  const clean = cleanUnderlyingSymbol(poolBaseSymbol);
  return clean === underlying || poolBaseSymbol.toUpperCase() === underlying;
}

@Injectable()
export class RwaVaultService {
  private readonly cache = new Map<string, { expiresAt: number; payload: any }>();
  private catalogCache: { expiresAt: number; items: DynamicStockEntry[] } | null = null;

  constructor(private readonly client: CoinGeckoClient) {}

  private async loadDynamicCatalog(): Promise<DynamicStockEntry[]> {
    if (this.catalogCache && this.catalogCache.expiresAt > Date.now()) {
      return this.catalogCache.items;
    }
    if (typeof this.client?.getV3 !== 'function') return [];

    const [markets, list] = await Promise.all([
      this.client
        .getV3('coins/markets', {
          vs_currency: 'usd',
          category: 'xstocks-ecosystem',
          order: 'market_cap_desc',
          per_page: '40',
        })
        .catch(() => []),
      this.client.getV3('coins/list', { include_platform: 'true' }).catch(() => []),
    ]);

    const mintsById = new Map<string, string>();
    if (Array.isArray(list)) {
      for (const coin of list) {
        const sol = coin?.platforms?.solana;
        if (typeof coin?.id === 'string' && typeof sol === 'string' && SOLANA_MINT_RE.test(sol)) {
          mintsById.set(coin.id, sol);
        }
      }
    }

    const candidates: DynamicStockEntry[] = [];
    if (Array.isArray(markets)) {
      for (const coin of markets) {
        const mint = mintsById.get(coin?.id);
        if (!mint) continue;
        const rawSym = String(coin.symbol || coin.id || '').trim();
        const symbol = /x$/i.test(rawSym)
          ? rawSym.slice(0, -1).toUpperCase() + 'x'
          : rawSym.toUpperCase();
        const underlying = cleanUnderlyingSymbol(symbol);
        if (!underlying) continue;
        candidates.push({
          underlying,
          symbol,
          mintAddress: mint,
          imageUrl: typeof coin.image === 'string' ? coin.image : null,
        });
      }
    }

    const byUpper = new Map(candidates.map((c) => [c.symbol.toUpperCase(), c]));
    const ordered: DynamicStockEntry[] = [];
    for (const sym of PREFERRED_STOCKS) {
      const hit = byUpper.get(sym);
      if (hit) ordered.push(hit);
    }
    for (const item of candidates) {
      if (!ordered.some((entry) => entry.mintAddress === item.mintAddress)) {
        ordered.push(item);
      }
    }

    if (ordered.length > 0) {
      this.catalogCache = { expiresAt: Date.now() + 30 * 60_000, items: ordered };
    }
    return ordered;
  }

  private async resolveTarget(
    symbol?: string,
    mint?: string,
  ): Promise<{ underlying: string; primary: DynamicStockEntry | null } | null> {
    const catalog = await this.loadDynamicCatalog();
    if (mint) {
      const match = catalog.find((entry) => entry.mintAddress === mint);
      if (match) return { underlying: match.underlying, primary: match };
      return null;
    }

    const cleanSym = cleanUnderlyingSymbol(symbol);
    if (!cleanSym) {
      const first = catalog[0] ?? null;
      return first ? { underlying: first.underlying, primary: first } : { underlying: 'NVDA', primary: null };
    }

    const match = catalog.find((entry) => entry.underlying === cleanSym) ?? null;
    return match ? { underlying: match.underlying, primary: match } : null;
  }

  async supportedAssets() {
    const catalog = await this.loadDynamicCatalog();
    return {
      data: catalog.map((spec) => ({
        type: 'token',
        id: 'solana_' + spec.mintAddress,
        attributes: { name: spec.symbol, address: spec.mintAddress },
        relationships: { base_token: { data: { id: 'solana_' + spec.mintAddress } } },
      })),
    };
  }

  async inspect(query: { symbol?: string; mint?: string }) {
    const target = await this.resolveTarget(query.symbol, query.mint);
    if (!target) return { noData: true, mint: query.mint };
    const { underlying, primary } = target;
    const cacheKey = `${underlying}:${query.mint ?? ''}`;
    const existing = this.cache.get(cacheKey);
    if (existing && existing.expiresAt > Date.now()) {
      return existing.payload;
    }

    const issuers: VaultIssuerSpec[] = [];
    const seenPools = new Set<string>();

    const addIssuer = (spec: VaultIssuerSpec) => {
      const key = `${spec.network}:${spec.poolAddress}`;
      if (seenPools.has(key) || issuers.length >= 4) return;
      seenPools.add(key);
      issuers.push(spec);
    };

    const [primaryTokenRes, searchRes] = await Promise.all([
      primary
        ? this.client.get(`networks/solana/tokens/${primary.mintAddress}`, { include: 'top_pools' }).catch(() => null)
        : Promise.resolve(null),
      this.client.get('search/pools', { query: underlying, include: 'base_token' }).catch(() => null),
    ]);

    const primaryAttrs = primaryTokenRes?.data?.attributes;
    const primaryLogo =
      (typeof primaryAttrs?.image_url === 'string' ? primaryAttrs.image_url : null) ??
      primary?.imageUrl ??
      null;

    if (primary && Array.isArray(primaryTokenRes?.included)) {
      const topPool = primaryTokenRes.included
        .filter((item: any) => item?.type === 'pool' && item?.attributes?.address)
        .sort(
          (a: any, b: any) =>
            Number(b?.attributes?.reserve_in_usd ?? 0) - Number(a?.attributes?.reserve_in_usd ?? 0),
        )[0];
      if (topPool?.attributes?.address) {
        addIssuer({
          symbol: primary.symbol,
          issuer: 'xStocks',
          chain: 'Solana',
          network: 'solana',
          poolAddress: topPool.attributes.address,
          mintAddress: primary.mintAddress,
          fallbackImage: primaryLogo,
        });
      }
    }

    const searchTokenImages = new Map<string, string>();
    for (const inc of searchRes?.included ?? []) {
      if (inc?.id && inc?.attributes?.image_url) {
        searchTokenImages.set(inc.id, inc.attributes.image_url);
      }
    }
    for (const pool of searchRes?.data ?? []) {
      if (issuers.length >= 4) break;
      const net = pool?.relationships?.network?.data?.id ?? pool?.id?.split('_')[0];
      if (net !== 'solana' && net !== 'eth' && net !== 'base') continue;
      const addr = pool?.attributes?.address;
      if (!addr) continue;
      const baseId = pool?.relationships?.base_token?.data?.id ?? '';
      const baseSym = pool?.attributes?.name?.split(' / ')[0]?.trim() || '';
      if (!baseSym || !matchesUnderlyingSymbol(baseSym, underlying)) continue;
      addIssuer({
        symbol: baseSym.slice(0, 10),
        issuer: inferIssuerLabel(baseSym, net),
        chain: net === 'solana' ? 'Solana' : net === 'eth' ? 'Ethereum' : 'Base',
        network: net,
        poolAddress: addr,
        mintAddress: baseId.includes('_') ? baseId.split('_')[1] : addr,
        fallbackImage: searchTokenImages.get(baseId) ?? primaryLogo,
      });
    }

    if (issuers.length === 0) {
      return { noData: true, mint: query.mint ?? primary?.mintAddress };
    }

    const results = await Promise.all(
      issuers.slice(0, 4).map(async (spec) => {
        const [poolRes, tradesRes] = await Promise.all([
          this.client
            .get(`networks/${spec.network}/pools/${spec.poolAddress}`, { include: 'base_token' })
            .catch(() => null),
          this.client
            .get(`networks/${spec.network}/pools/${spec.poolAddress}/trades`)
            .catch(() => null),
        ]);

        const attrs = poolRes?.data?.attributes;
        const includedToken = (poolRes?.included ?? []).find(
          (item: any) => item?.type === 'token' && item?.attributes?.image_url,
        );
        const priceUsd = Number(attrs?.base_token_price_usd);
        const reserveUsd = Number(attrs?.reserve_in_usd);
        const latestTrade = tradesRes?.data?.[0]?.attributes?.block_timestamp ?? null;
        const ageInfo = formatAgeTag(latestTrade);
        const symbolResolved = attrs?.name?.split(' / ')[0]?.trim() || spec.symbol;

        return {
          symbol: symbolResolved,
          label: `${symbolResolved} · ${spec.issuer}`,
          issuer: spec.issuer,
          mint: spec.mintAddress,
          poolAddress: spec.poolAddress,
          priceUsd: Number.isFinite(priceUsd) && priceUsd > 0 ? priceUsd : null,
          reserveUsd: Number.isFinite(reserveUsd) && reserveUsd > 0 ? reserveUsd : null,
          ageText: ageInfo.text,
          staleMinutes: ageInfo.staleMinutes,
          isStale: ageInfo.isStale,
          imageUrl: includedToken?.attributes?.image_url ?? spec.fallbackImage,
        };
      }),
    );

    if (query.mint) results.sort((a, b) => Number(b.mint === query.mint) - Number(a.mint === query.mint));
    const freshPeerPrices = results
      .slice(1)
      .filter((r) => r.priceUsd !== null && !r.isStale)
      .map((r) => r.priceUsd as number);
    const anyPeerPrices = results
      .slice(1)
      .filter((r) => r.priceUsd !== null)
      .map((r) => r.priceUsd as number);
    const peerMedian = median(freshPeerPrices.length > 0 ? freshPeerPrices : anyPeerPrices);

    const held = query.mint ? results.find((row) => row.mint === query.mint) : results[0];
    const deltaUsd = held?.priceUsd != null && peerMedian != null ? held.priceUsd - peerMedian : null;
    const diffPct =
      held?.priceUsd != null && peerMedian != null && peerMedian > 0
        ? (Math.abs(held.priceUsd - peerMedian) / peerMedian) * 100
        : 0;

    const slotStates = results.map((r) => {
      if (r.priceUsd === null) return 1;
      if (r.isStale) return 1;
      if (r.reserveUsd !== null && r.reserveUsd < 25_000) return 3;
      if (peerMedian && peerMedian > 0) {
        const pct = (Math.abs(r.priceUsd - peerMedian) / peerMedian) * 100;
        if (pct > 2) return 3;
        if (pct >= 0.5) return 2;
      }
      return 0;
    });

    const relayStates = results.map((r) => {
      if (r.priceUsd === null) return 2;
      if (r.reserveUsd !== null && r.reserveUsd < 25_000) return 2;
      if (peerMedian && peerMedian > 0) {
        const pct = (Math.abs(r.priceUsd - peerMedian) / peerMedian) * 100;
        if (pct > 2) return 2;
        if (r.isStale || pct >= 0.5) return 1;
      } else if (r.isStale) {
        return 1;
      }
      return 0;
    });

    const overallState = slotStates.includes(3)
      ? 3
      : slotStates.includes(2)
        ? 2
        : slotStates.includes(1)
          ? 1
          : 0;

    const now = new Date();
    const dd = String(now.getUTCDate()).padStart(2, '0');
    const mon = MONTH_NAMES[now.getUTCMonth()] ?? 'UTC';
    const hh = String(now.getUTCHours()).padStart(2, '0');
    const mm = String(now.getUTCMinutes()).padStart(2, '0');

    const payload = {
      headerTitle: 'Gecko Vault',
      relayHeaderTitle: `${underlying} · RWA ISSUERS`,
      clockText: `${hh}:${mm} UTC`,
      underlyingSymbol: underlying,
      sourceText: 'CoinGecko',
      contextText: `POOL SNAPSHOT · ${dd} ${mon}`,
      consensusText: peerMedian != null ? `REF $${peerMedian.toFixed(2)}` : 'REF —',
      rwaState: overallState,
      primaryMetricText: held?.priceUsd != null ? `$${held.priceUsd.toFixed(2)}` : '—',
      heldPriceLabel: `${held?.symbol ?? underlying} PRICE`,
      secondaryMetricText:
        deltaUsd !== null ? `${deltaUsd >= 0 ? '+' : '−'}$${Math.abs(deltaUsd).toFixed(2)}` : '—',
      comparisonLabel: 'VS PEER MEDIAN',
      diffPct: Number(diffPct.toFixed(2)),
      slots: results.map((r, idx) => {
        const bps =
          r.priceUsd != null && peerMedian != null && peerMedian > 0
            ? ((r.priceUsd - peerMedian) / peerMedian) * 10_000
            : null;
        const rState = relayStates[idx] ?? 0;
        const shortAge = r.ageText.replace(/ (AGO|STALE)$/i, '');
        const relayStatusText =
          r.reserveUsd != null && r.reserveUsd < 25_000
            ? 'THIN POOL'
            : r.isStale
              ? `STALE ${shortAge}`
              : bps != null && Math.abs(bps) >= 50
                ? 'SPREAD'
                : `SYNCED ${shortAge}`;
        const deltaText =
          bps != null ? `${bps >= 0 ? '+' : ''}${bps.toFixed(1)} bps` : '—';
        const needleAngle =
          rState === 2
            ? 45
            : rState === 1
              ? -45
              : Math.max(-45, Math.min(45, 17 + (bps ?? 0) * 0.25));

        return {
          symbolLabel: r.label,
          mint: r.mint,
          priceText: r.priceUsd !== null ? `$${r.priceUsd.toFixed(2)} · ${r.ageText}` : `— · ${r.ageText}`,
          priceOnlyText: r.priceUsd !== null ? `$${r.priceUsd.toFixed(2)}` : '—',
          liquidityText: r.reserveUsd !== null ? COMPACT_USD.format(r.reserveUsd) : '—',
          deltaText,
          relayStatusText,
          relayState: rState,
          needleAngle: Number(needleAngle.toFixed(1)),
          imageUrl: r.imageUrl,
          state: slotStates[idx] ?? 0,
        };
      }),
    };

    this.cache.set(cacheKey, { expiresAt: Date.now() + 2 * 60_000, payload });
    return payload;
  }
}
