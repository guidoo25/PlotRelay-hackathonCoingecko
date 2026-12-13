import { Injectable } from '@nestjs/common';
import { CoinGeckoClient } from './coingecko.client';

type VaultIssuerSpec = {
  symbol: string;
  issuer: string;
  chain: string;
  network: 'solana' | 'eth' | 'base';
  poolAddress: string;
  mintAddress: string;
};

type VaultConfig = {
  underlying: string;
  fallbackLogo: string;
  issuers: VaultIssuerSpec[];
};

const VAULT_CATALOG: Record<string, VaultConfig> = {
  NVDA: {
    underlying: 'NVDA',
    fallbackLogo: 'https://assets.coingecko.com/coins/images/69939/large/nvdax.png',
    issuers: [
      {
        symbol: 'NVDAx',
        issuer: 'xStocks',
        chain: 'Solana',
        network: 'solana',
        poolAddress: '49iMatQtoyabsYAQc8GafVq6aeBFVDxSRH44oiatyyw6',
        mintAddress: 'Xsc9qvGR1efVDFGLrVsmkzv3qi45LTBjeUKSPmx9qEh',
      },
      {
        symbol: 'NVDAon',
        issuer: 'Ondo',
        chain: 'Ethereum',
        network: 'eth',
        poolAddress: '0x6ee97dea63c77d1aee3f403bff4ad1def3fb6683',
        mintAddress: '0x2d1f7226bd1f780af6b9a49dcc0ae00e8df4bdee',
      },
      {
        symbol: 'NVDA',
        issuer: 'Backpack',
        chain: 'Solana',
        network: 'solana',
        poolAddress: '8HLazC9JupCbmQViNXmZCaQAHZ5opSk2YHH1Yim5SLaQ',
        mintAddress: 'G7A3h5fA1k2s9mQ9xJ9K7E8B5F2dC4Z8M3qL9R2P1V4T',
      },
      {
        symbol: 'NVDAc',
        issuer: 'Coinbase',
        chain: 'Base',
        network: 'base',
        poolAddress: '0xf668e21993f0acd7ab00bb1cfbaed0df28a3c8ec',
        mintAddress: '0x000000000000000000000000000000000000nvda',
      },
    ],
  },
  TSLA: {
    underlying: 'TSLA',
    fallbackLogo: 'https://assets.coingecko.com/coins/images/55562/large/tslax.png',
    issuers: [
      {
        symbol: 'TSLAx',
        issuer: 'xStocks',
        chain: 'Solana',
        network: 'solana',
        poolAddress: 'B6y5w4k1V3yHq8P4t5g9X9V1y3p9Z7X1F3K5Q8H9S3v',
        mintAddress: 'XsDoVfqeBukxuZHWhdvWHBhgEHjGNst4MLodqsJHzoB',
      },
    ],
  },
  GOOGL: {
    underlying: 'GOOGL',
    fallbackLogo: 'https://assets.coingecko.com/coins/images/69935/large/googlx.png',
    issuers: [
      {
        symbol: 'GOOGLx',
        issuer: 'xStocks',
        chain: 'Solana',
        network: 'solana',
        poolAddress: 'A5t9xR2G1d9kQ3V8F9W2Y5X8H7Z2p6K4n9M1S5J3T8q',
        mintAddress: 'XsCPL9dNWBMvFtTmwcCA5v3xWBPBCszH1Xs1v222k1R',
      },
    ],
  },
  MSTR: {
    underlying: 'MSTR',
    fallbackLogo: 'https://assets.coingecko.com/coins/images/69941/large/mstrx.png',
    issuers: [
      {
        symbol: 'MSTRx',
        issuer: 'xStocks',
        chain: 'Solana',
        network: 'solana',
        poolAddress: '6kP4B7X9Z5h1N3v7M8Y2c5Q1w9F4j6K3n8T5S2R7p4',
        mintAddress: 'XsP7xzNPvEHS1m6qfanPUGjNmdnmsLKEoNAnHjdxxyZ',
      },
    ],
  },
};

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

@Injectable()
export class RwaVaultService {
  private readonly cache = new Map<string, { expiresAt: number; payload: any }>();

  constructor(private readonly client: CoinGeckoClient) {}

  private resolveUnderlying(symbol?: string, mint?: string): string {
    const cleanSym = (symbol ?? '').trim().toUpperCase().replace(/(X|ON|C)$/i, '');
    if (mint) {
      for (const [key, cfg] of Object.entries(VAULT_CATALOG)) {
        if (cfg.issuers.some((iss) => iss.mintAddress === mint)) return key;
      }
    }
    if (!mint && cleanSym && Object.hasOwn(VAULT_CATALOG, cleanSym)) return cleanSym;
    return mint || cleanSym ? '' : 'NVDA';
  }

  supportedAssets() {
    return { data: Object.values(VAULT_CATALOG).flatMap(cfg => cfg.issuers
      .filter(spec => spec.network === 'solana' && spec.issuer === 'xStocks')
      .map(spec => ({
        type: 'token', id: 'solana_' + spec.mintAddress,
        attributes: { name: spec.symbol, address: spec.mintAddress },
        relationships: { base_token: { data: { id: 'solana_' + spec.mintAddress } } },
      }))) };
  }

  async inspect(query: { symbol?: string; mint?: string }) {
    const underlying = this.resolveUnderlying(query.symbol, query.mint);
    if (!underlying) return { noData: true, mint: query.mint };
    const cacheKey = `${underlying}:${query.mint ?? ''}`;
    const existing = this.cache.get(cacheKey);
    if (existing && existing.expiresAt > Date.now()) {
      return existing.payload;
    }

    const cfg = VAULT_CATALOG[underlying] ?? VAULT_CATALOG.NVDA;
    let issuers: VaultIssuerSpec[] = [...cfg.issuers];

    // Enrich missing issuers dynamically via CoinGecko search/pools when needed
    if (issuers.length < 4) {
      const search = await this.client
        .get('search/pools', { query: `${underlying}x`, include: 'base_token' })
        .catch(() => null);
      const tokenImages = new Map<string, string>();
      for (const inc of search?.included ?? []) {
        if (inc?.id && inc?.attributes?.image_url) {
          tokenImages.set(inc.id, inc.attributes.image_url);
        }
      }
      for (const pool of search?.data ?? []) {
        if (issuers.length >= 4) break;
        const net = pool?.relationships?.network?.data?.id ?? pool?.id?.split('_')[0];
        if (net !== 'solana' && net !== 'eth' && net !== 'base') continue;
        const addr = pool?.attributes?.address;
        if (!addr || issuers.some((x) => x.poolAddress === addr)) continue;
        const baseId = pool?.relationships?.base_token?.data?.id ?? '';
        const baseSym = pool?.attributes?.name?.split(' / ')[0]?.trim() || `${underlying}`;
        issuers.push({
          symbol: baseSym.slice(0, 10),
          issuer: net === 'solana' ? 'Solana' : net === 'eth' ? 'Ethereum' : 'Base',
          chain: net,
          network: net,
          poolAddress: addr,
          mintAddress: baseId.includes('_') ? baseId.split('_')[1] : addr,
        });
      }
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
          imageUrl: includedToken?.attributes?.image_url ?? cfg.fallbackLogo,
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

    const held = query.mint ? results.find(row => row.mint === query.mint) : results[0];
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
