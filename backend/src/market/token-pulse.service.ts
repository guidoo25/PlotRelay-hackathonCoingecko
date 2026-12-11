import { HttpException, Injectable, NotFoundException } from '@nestjs/common';
import { CoinGeckoClient } from './coingecko.client';

const transactionWindows = { '5M': 'm5', '1H': 'h1', '24H': 'h24' } as const;
export type PulseTimeframe = keyof typeof transactionWindows;
type TransactionWindow = (typeof transactionWindows)[PulseTimeframe];
type Transactions = { buys?: number; sells?: number };
type Relationship = { data?: { id?: string } };

type TokenResponse = {
  data?: {
    attributes?: {
      symbol?: string;
      market_cap_usd?: string | null;
      image_url?: string;
      price_usd?: string | null;
      volume_usd?: { h24?: string };
    };
  };
  included?: {
    type: string;
    attributes?: {
      address?: string;
      reserve_in_usd?: string;
      base_token_price_usd?: string;
      quote_token_price_usd?: string;
      price_change_percentage?: { h24?: string };
      volume_usd?: { h24?: string };
      transactions?: Partial<Record<TransactionWindow | 'h24', Transactions>>;
    };
    relationships?: { base_token?: Relationship; quote_token?: Relationship };
  }[];
};

type PoolLookupResponse = {
  data?: {
    relationships?: { base_token?: Relationship };
  };
};

function nonnegative(value: unknown): number | null {
  if (typeof value !== 'number' && (typeof value !== 'string' || !value.trim())) return null;
  const number = Number(value);
  return Number.isFinite(number) && number >= 0 ? number : null;
}

function rankedPools(token: TokenResponse, address: string) {
  const id = 'solana_' + address;
  const pools = (token.included ?? []).flatMap(pool => {
    const reserve = nonnegative(pool.attributes?.reserve_in_usd);
    const isBase = pool.relationships?.base_token?.data?.id === id;
    const isQuote = pool.relationships?.quote_token?.data?.id === id;
    return pool.type === 'pool' && reserve !== null && (isBase || isQuote)
      ? [{ pool, reserve, isBase }]
      : [];
  });
  return pools.sort((a, b) => b.reserve - a.reserve);
}

const usd = new Intl.NumberFormat('en-US', {
  style: 'currency',
  currency: 'USD',
  notation: 'compact',
  maximumFractionDigits: 1,
});
const percentage = new Intl.NumberFormat('en-US', { maximumFractionDigits: 1 });
const clock = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'UTC', hour: '2-digit', minute: '2-digit',
});

@Injectable()
export class TokenPulse {
  private trendingCache: { expiresAt: number; ranksBySymbol: Map<string, number> } | null = null;

  constructor(private readonly market: CoinGeckoClient) {}

  private async getTrendingBySymbol(): Promise<Map<string, number>> {
    if (this.trendingCache && this.trendingCache.expiresAt > Date.now()) {
      return this.trendingCache.ranksBySymbol;
    }
    const ranksBySymbol = new Map<string, number>();
    const trending = await this.market.getV3('search/trending').catch(() => null);
    const coins = Array.isArray(trending?.coins) ? trending.coins : [];
    coins.forEach((entry: any, idx: number) => {
      const sym = String(entry?.item?.symbol ?? '').trim().toUpperCase();
      if (sym && !ranksBySymbol.has(sym)) ranksBySymbol.set(sym, idx + 1);
    });
    this.trendingCache = { expiresAt: Date.now() + 5 * 60 * 1000, ranksBySymbol };
    return ranksBySymbol;
  }

  async forPoolOrToken(address: string, timeframe: PulseTimeframe) {
    try {
      return await this.forToken(address, timeframe);
    } catch (error) {
      const is404 =
        error instanceof NotFoundException ||
        (error instanceof HttpException && error.getStatus() === 404);
      if (!is404) throw error;
      const pool = await this.market
        .get('networks/solana/pools/' + address)
        .catch(() => null) as PoolLookupResponse | null;
      const baseId = pool?.data?.relationships?.base_token?.data?.id ?? '';
      const baseMint = baseId.startsWith('solana_') ? baseId.slice('solana_'.length) : '';
      if (!baseMint) throw error;
      return this.forToken(baseMint, timeframe);
    }
  }

  async priceComparison(address: string) {
    const token: TokenResponse = await this.market.get('networks/solana/tokens/' + address, {
      include: 'top_pools',
    });
    const reference = token.data?.attributes?.price_usd;
    const selected = rankedPools(token, address).find(({ pool, isBase }) => {
      const price = isBase ? pool.attributes?.base_token_price_usd : pool.attributes?.quote_token_price_usd;
      return !!pool.attributes?.address && (nonnegative(price) ?? 0) > 0;
    });
    const spot = selected?.isBase ? selected.pool.attributes?.base_token_price_usd
      : selected?.pool.attributes?.quote_token_price_usd;
    return {
      poolAddress: selected?.pool.attributes?.address ?? null,
      poolPriceUsd: spot ?? null,
      referencePriceUsd: (nonnegative(reference) ?? 0) > 0 ? reference : null,
    };
  }

  async forToken(address: string, timeframe: PulseTimeframe) {
    const path = 'networks/solana/tokens/' + address;
    const [token, info, trendingRanks] = await Promise.all([
      this.market.get(path, { include: 'top_pools' }) as Promise<TokenResponse>,
      this.market.get(path + '/info').catch((error: unknown) => {
        if (error instanceof HttpException && [403, 404].includes(error.getStatus())) return null;
        throw error;
      }),
      this.getTrendingBySymbol(),
    ]);
    const attributes = token.data?.attributes;
    if (!attributes) throw new NotFoundException('Solana token not found');

    const selected = rankedPools(token, address)[0];
    const reserve = selected?.reserve ?? null;
    const marketCap = nonnegative(attributes.market_cap_usd);
    const liquidityRatio = reserve !== null && marketCap !== null && marketCap > 0
      ? 100 * (reserve / marketCap)
      : null;

    const transactions = selected?.pool.attributes?.transactions?.[transactionWindows[timeframe]];
    // Pool direction is expressed relative to the base token.
    const buys = selected?.isBase ? transactions?.buys : transactions?.sells;
    const sells = selected?.isBase ? transactions?.sells : transactions?.buys;
    const buyPressure = buys !== undefined && sells !== undefined &&
      Number.isSafeInteger(buys) && Number.isSafeInteger(sells) && buys >= 0 && sells >= 0 && buys + sells > 0
      ? 100 * buys / (buys + sells)
      : null;
    const roundedBuys = buyPressure === null ? null : Math.round(buyPressure);
    const infoAttrs = info?.data?.attributes;
    const gtScore = nonnegative(infoAttrs?.gt_score);
    const roundedGt = gtScore === null ? null : Math.round(Math.min(100, gtScore));
    const top10Pct = nonnegative(infoAttrs?.holders?.top_10_holders_percentage);
    const hasMintRisk = typeof infoAttrs?.mint_authority === 'string' && infoAttrs.mint_authority.trim().length > 0;
    const hasFreezeRisk = typeof infoAttrs?.freeze_authority === 'string' && infoAttrs.freeze_authority.trim().length > 0;
    const hasConcentrationRisk = top10Pct !== null && top10Pct >= 50;
    const isHoneypot = roundedGt !== null && roundedGt < 25 && hasFreezeRisk;

    const refPrice = nonnegative(attributes.price_usd);
    const rawSpot = selected?.isBase
      ? selected?.pool.attributes?.base_token_price_usd
      : selected?.pool.attributes?.quote_token_price_usd;
    const spotPrice = nonnegative(rawSpot);
    const spreadBps = spotPrice !== null && refPrice !== null && refPrice > 0
      ? Math.round(((spotPrice - refPrice) / refPrice) * 10_000)
      : 0;
    const absBps = Math.abs(spreadBps);
    const priceFairnessState = absBps <= 75 ? 0 : absBps <= 250 ? 1 : 2;

    const rawH24 = Number(selected?.pool.attributes?.price_change_percentage?.h24);
    const h24ChangePct = Number.isFinite(rawH24) ? rawH24 : null;
    const marketMood = h24ChangePct === null || Math.abs(h24ChangePct) < 3 ? 0 : h24ChangePct >= 3 ? 1 : 2;

    const tokenSymbol = attributes.symbol?.trim() || address.slice(0, 6);
    const buyPct = buyPressure ?? 50;
    const momAdjust = h24ChangePct === null ? 0 : Math.max(-20, Math.min(20, h24ChangePct * 0.8));
    const sentimentPct = Math.round(Math.max(5, Math.min(95, buyPct + momAdjust)));
    const isBullish = sentimentPct >= 58;
    const isBearish = sentimentPct <= 42;
    const crowdState = isBullish ? 0 : isBearish ? 2 : 1;
    const vol24hUsd = nonnegative(attributes.volume_usd?.h24) ?? nonnegative(selected?.pool.attributes?.volume_usd?.h24);
    const h24Txns = selected?.pool.attributes?.transactions?.h24;
    const totalTxns24h = (h24Txns?.buys ?? 0) + (h24Txns?.sells ?? 0);
    const trendingRank = trendingRanks.get(tokenSymbol.toUpperCase()) ?? null;

    return {
      tokenSymbol,
      gtScoreText: roundedGt === null ? 'GT —' : `GT ${roundedGt}`,
      gtScore: roundedGt,
      timeframeText: timeframe,
      clockText: clock.format(new Date()),
      liquidityText: reserve === null ? '— LIQ' : `${usd.format(reserve)} LIQ`,
      mcapRatioText: liquidityRatio === null ? '— MCAP' : `${percentage.format(liquidityRatio)}% MCAP`,
      buysText: roundedBuys === null ? '— BUYS' : `${roundedBuys}% BUYS`,
      sellsText: roundedBuys === null ? '— SELLS' : `${100 - roundedBuys}% SELLS`,
      liquidityRatioPct: Math.min(100, liquidityRatio ?? 0),
      buyPressurePct: buyPressure ?? 0,
      reserveUsd: reserve !== null ? Math.round(reserve) : null,
      vol24hUsd: vol24hUsd !== null ? Math.round(vol24hUsd) : null,
      isLowLiquidity: (reserve !== null && reserve < 15_000) || (liquidityRatio !== null && liquidityRatio < 1),
      isHeavyDump: buyPressure !== null && buyPressure < 35,
      imageUrl: attributes.image_url ?? null,
      poolAddress: selected?.pool.attributes?.address ?? null,
      poolPriceUsd: spotPrice,
      referencePriceUsd: refPrice,
      spreadBps,
      priceFairnessState,
      h24ChangePct,
      marketMood,
      hasMintRisk,
      hasFreezeRisk,
      hasConcentrationRisk,
      isHoneypot,
      top10Pct: top10Pct !== null ? Math.round(top10Pct) : null,
      scoreHeaderText: roundedGt === null ? `${tokenSymbol.toUpperCase()} · GT --` : `${tokenSymbol.toUpperCase()} · GT ${roundedGt}/100`,
      statusBadgeText: isHoneypot ? 'HIGH RISK' : (hasMintRisk || hasFreezeRisk || hasConcentrationRisk) ? 'ALERTS ACTIVE' : `GT ${roundedGt ?? '--'} · CLEAR`,
      mintStatusText: hasMintRisk ? 'MINT · ACTIVE' : 'MINT · INACTIVE',
      freezeStatusText: hasFreezeRisk ? 'FREEZE · ACTIVE' : 'FREEZE · INACTIVE',
      whalePctText: top10Pct === null ? '-- TOP10' : `${Math.round(top10Pct)}% TOP10`,
      sentimentPct,
      crowdState,
      isBullish,
      isBearish,
      sentimentText: `${sentimentPct}% ${isBullish ? 'BULLISH' : isBearish ? 'BEARISH' : 'NEUTRAL'}`,
      watchlistText: vol24hUsd !== null ? `${usd.format(vol24hUsd)} 24H VOL` : `${totalTxns24h.toLocaleString('en-US')} TXNS`,
      trendingText: trendingRank !== null
        ? `TRENDING #${trendingRank}`
        : h24ChangePct !== null
          ? `${h24ChangePct >= 0 ? '+' : ''}${h24ChangePct.toFixed(1)}% 24H`
          : 'SOLANA DEX',
      hasLiquidityRatio: liquidityRatio !== null,
      hasTradePressure: buyPressure !== null,
    };
  }
}
