import { authority, topTen } from './trade-signals';
import { HttpException, Injectable, NotFoundException } from '@nestjs/common';
import { CoinGeckoClient } from './coingecko.client';

const transactionWindows = { '5M': 'm5', '1H': 'h1', '24H': 'h24' } as const;
export type PulseTimeframe = keyof typeof transactionWindows;
type TransactionWindow = (typeof transactionWindows)[PulseTimeframe];
type Transactions = { buys?: number; sells?: number };
type Relationship = { data?: { id?: string } };

type TokenResponse = {
  data?: {
    id?: string;
    attributes?: {
      coingecko_coin_id?: string;
      symbol?: string;
      market_cap_usd?: string | null;
      image_url?: string;
      price_usd?: string | null;
      last_trade_timestamp?: string | number;
      price_change_percentage?: { h24?: string | number | null };
      volume_usd?: { h24?: string };
    };
  };
  included?: {
    type: string;
    attributes?: {
      address?: string;
      pool_created_at?: string;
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

function tradeTimestamp(value: unknown): number | null {
  const numeric = nonnegative(value);
  if (numeric !== null) return Math.floor(numeric);
  if (typeof value === 'string' && value.trim()) {
    const parsed = Date.parse(value);
    if (Number.isFinite(parsed) && parsed > 0) return Math.floor(parsed / 1000);
  }
  return null;
}

type TradeItem = {
  attributes?: {
    block_timestamp?: string;
    from_token_address?: string;
    to_token_address?: string;
    price_from_in_usd?: string;
    price_to_in_usd?: string;
  };
};

function latestTrade(
  res: { data?: TradeItem[] } | null | undefined,
  mint?: string,
): { timestamp: number | null; priceUsd: number | null; hasEmptyTrades: boolean } {
  const hasEmptyTrades = Array.isArray(res?.data) && res.data.length === 0;
  const rows = Array.isArray(res?.data) ? res.data : [];
  let bestTs: number | null = null;
  let bestPrice: number | null = null;
  for (const row of rows) {
    const attrs = row?.attributes;
    const ts = tradeTimestamp(attrs?.block_timestamp);
    if (ts !== null && (bestTs === null || ts > bestTs)) {
      bestTs = ts;
      if (mint) {
        bestPrice = attrs?.to_token_address === mint
          ? nonnegative(attrs.price_to_in_usd)
          : attrs?.from_token_address === mint
            ? nonnegative(attrs.price_from_in_usd)
            : null;
      }
    }
  }
  return { timestamp: bestTs, priceUsd: bestPrice, hasEmptyTrades };
}

function tradeAge(timestamp: unknown, now: number) {
  const last = tradeTimestamp(timestamp);
  const age = last && Number.isInteger(last) && last <= now ? now - last : null;
  const beatState = age === null ? 5 : age < 60 ? 0 : age < 300 ? 1 : age < 900 ? 2 : age < 3600 ? 3 : 4;
  const ageText = age === null ? '—' : age < 60 ? age + 's' : age < 3600 ? Math.floor(age / 60) + 'm'
    : age < 86400 ? Math.floor(age / 3600) + 'h ' + Math.floor(age % 3600 / 60) + 'm' : Math.floor(age / 86400) + 'd';
  return { age, ageText, beatState };
}

function tradePrice(raw: unknown) {
  const price = nonnegative(raw);
  return !price ? '—' : '$' + (price < 0.000001 ? price.toExponential(2) :
    price.toLocaleString('en-US', price < 1 ? { maximumSignificantDigits: 4 } :
      { minimumFractionDigits: 2, maximumFractionDigits: 2 }));
}

function isFreshZeroSwapPool(pool: NonNullable<TokenResponse['included']>[number]['attributes'] | undefined, nowMs = Date.now()): boolean {
  if (!pool) return false;
  const h24 = pool.transactions?.h24;
  const txCount = (nonnegative(h24?.buys) ?? 0) + (nonnegative(h24?.sells) ?? 0);
  if (txCount > 0) return false;
  if (!pool.pool_created_at) return true;
  const createdMs = Date.parse(pool.pool_created_at);
  if (!Number.isFinite(createdMs)) return true;
  const ageHours = (nowMs - createdMs) / 3_600_000;
  return ageHours >= 0 && ageHours <= 24;
}

const defaultRadar = [
  'So11111111111111111111111111111111111111112',
  'JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN',
  'DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263',
  'EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm',
  'jtojtomepa8beP8AuQc6eXt5FriJwfFMwQx2v2f9mCL',
  'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v',
];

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
  private trendingCache: { expiresAt: number; ranksByCoinId: Map<string, number> } | null = null;

  constructor(private readonly market: CoinGeckoClient) { }

  private async getTrendingByCoinId(): Promise<Map<string, number>> {
    if (this.trendingCache && this.trendingCache.expiresAt > Date.now()) {
      return this.trendingCache.ranksByCoinId;
    }
    const ranksByCoinId = new Map<string, number>();
    const trending = await this.market.getV3('search/trending').catch(() => null);
    const coins = Array.isArray(trending?.coins) ? trending.coins : [];
    coins.forEach((entry: any, idx: number) => {
      const sym = String(entry?.item?.id ?? '').trim();
      if (sym && !ranksByCoinId.has(sym)) ranksByCoinId.set(sym, idx + 1);
    });
    this.trendingCache = { expiresAt: Date.now() + 5 * 60 * 1000, ranksByCoinId };
    return ranksByCoinId;
  }

  async forPoolOrToken(address: string, timeframe: PulseTimeframe, pet = false) {
    try {
      return await this.forToken(address, timeframe, pet);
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
      return this.forToken(baseMint, timeframe, pet);
    }
  }

  async radar(wallet?: string, custom: string[] = []) {
    let requested = custom;
    const walletSymbols = new Map<string, string>();
    if (!custom.length && wallet) {
      const res = await this.market.get('wallets/' + wallet + '/balances', { networks: 'solana' }).catch(() => null);
      const balances: { value_usd?: number; token_type?: string; address?: string; symbol?: string }[] =
        res?.data?.attributes?.balances ?? [];
      for (const asset of balances) {
        const mint = asset.token_type === 'native' ? defaultRadar[0] : asset.address ?? '';
        if (mint && asset.symbol?.trim() && !walletSymbols.has(mint)) {
          walletSymbols.set(mint, asset.symbol.trim());
        }
      }
      requested = [...balances].sort((a, b) => (nonnegative(b.value_usd) ?? 0) - (nonnegative(a.value_usd) ?? 0))
        .map(asset => asset.token_type === 'native' ? defaultRadar[0] : asset.address ?? '');
    } else if (!custom.length) requested = defaultRadar;
    const slots = [...new Set(requested.filter(m => /^[1-9A-HJ-NP-Za-km-z]{32,44}$/.test(m)))].slice(0, 6);
    // Canonical order shares cached market data without moving the user's channels.
    const response = slots.length ? await this.market.get('networks/solana/tokens/multi/' +
      [...slots].sort().join(',')).catch(() => null) : null;
    const tokens = new Map<string, { symbol?: string; price_usd?: string; last_trade_timestamp?: string | number }>();
    for (const item of response?.data ?? []) {
      const key = item.attributes?.address ?? item.id?.replace(/^solana_/, '');
      if (key && item.attributes) tokens.set(key, item.attributes);
    }
    const tradeByMint = new Map<string, { timestamp: number | null; priceUsd: number | null; isNewPool: boolean; isStaleEmpty: boolean }>();
    await Promise.all(slots.map(async mint => {
      if (tradeTimestamp(tokens.get(mint)?.last_trade_timestamp) !== null) return;
      const res = await this.market.get('networks/solana/tokens/' + mint + '/trades').catch(() => null);
      const parsed = latestTrade(res, mint);
      let isNewPool = false;
      let isStaleEmpty = false;
      if (parsed.timestamp === null && parsed.hasEmptyTrades) {
        const tok = await this.market.get('networks/solana/tokens/' + mint, { include: 'top_pools' }).catch(() => null) as TokenResponse | null;
        const topPool = tok ? (rankedPools(tok, mint)[0]?.pool ?? tok.included?.find(p => p.type === 'pool')) : undefined;
        if (topPool) {
          isNewPool = isFreshZeroSwapPool(topPool.attributes);
          if (!isNewPool) isStaleEmpty = true;
        }
      }
      tradeByMint.set(mint, { timestamp: parsed.timestamp, priceUsd: parsed.priceUsd, isNewPool, isStaleEmpty });
    }));
    const now = Math.floor(Date.now() / 1000);
    const numbers: Record<string, number> = {};
    const strings: Record<string, string> = {};
    for (let i = 0; i < 6; i++) {
      const mint = slots[i];
      const data = tokens.get(mint);
      const fallbackTrade = mint ? tradeByMint.get(mint) : undefined;
      const prefix = 'slot' + (i + 1);
      const { ageText, beatState } = tradeAge(data?.last_trade_timestamp ?? fallbackTrade?.timestamp, now);
      const isNew = beatState === 5 && fallbackTrade?.isNewPool === true;
      const isStale = beatState === 5 && fallbackTrade?.isStaleEmpty === true;
      strings[prefix + 'Symbol'] = (data?.symbol?.trim() || (mint ? walletSymbols.get(mint) : undefined) || '').slice(0, 12) ||
        (mint ? mint.slice(0, 4) + '…' + mint.slice(-4) : '—');
      strings[prefix + 'Price'] = tradePrice(data?.price_usd ?? fallbackTrade?.priceUsd);
      strings[prefix + 'Age'] = isNew ? 'NEW' : isStale ? '24h+' : ageText;
      numbers[prefix + 'State'] = isNew ? 6 : isStale ? 4 : beatState;
    }
    return { strings, numbers };
  }

  async heartbeat(mint?: string, pool?: string) {
    let address = mint;
    if (!address && pool) {
      const lookup = await this.market.get('networks/solana/pools/' + pool).catch(() => null) as PoolLookupResponse | null;
      const id = lookup?.data?.relationships?.base_token?.data?.id;
      if (id?.startsWith('solana_')) address = id.slice(7);
    }
    if (!address && !pool) address = 'So11111111111111111111111111111111111111112';
    // Same request key as priceComparison and tradeInsights.
    const token: TokenResponse | null = address ? await this.market.get('networks/solana/tokens/' + address,
      { include: 'top_pools' }).catch(() => null) : null;
    const attrs = token?.data?.attributes;
    const top = token && address ? rankedPools(token, address)[0] : null;
    let lastTradeTs = tradeTimestamp(attrs?.last_trade_timestamp);
    let emptyTrades = false;
    if (lastTradeTs === null && address) {
      const tokenTrades = await this.market.get('networks/solana/tokens/' + address + '/trades').catch(() => null);
      const parsed = latestTrade(tokenTrades);
      lastTradeTs = parsed.timestamp;
      emptyTrades = parsed.hasEmptyTrades;
    }
    if (lastTradeTs === null) {
      const poolAddr = pool ?? top?.pool.attributes?.address;
      if (poolAddr) {
        const poolTrades = await this.market.get('networks/solana/pools/' + poolAddr + '/trades').catch(() => null);
        const parsed = latestTrade(poolTrades);
        lastTradeTs = parsed.timestamp;
        if (parsed.hasEmptyTrades) emptyTrades = true;
      }
    }
    const now = Math.floor(Date.now() / 1000);
    const parsedAge = tradeAge(lastTradeTs, now);
    const hasPool = Boolean(top) || Boolean(pool);
    const isNewPool = parsedAge.beatState === 5 && emptyTrades && hasPool && (top ? isFreshZeroSwapPool(top.pool.attributes) : true);
    const isStaleEmpty = parsedAge.beatState === 5 && emptyTrades && hasPool && !isNewPool;
    const beatState = isNewPool ? 6 : isStaleEmpty ? 4 : parsedAge.beatState;
    const ageText = isNewPool ? 'NEW' : isStaleEmpty ? '24h+' : parsedAge.ageText;
    const age = parsedAge.age;
    const volume = nonnegative(top?.pool.attributes?.volume_usd?.h24);
    const trades = top?.pool.attributes?.transactions?.h24;
    const count = (value?: number) => nonnegative(value)?.toLocaleString('en-US') ?? '—';
    return {
      strings: {
        symbol: attrs?.symbol?.trim().slice(0, 14) || (address ? address.slice(0, 4) + '…' + address.slice(-4) : '—'),
        asOf: clock.format(now * 1000) + ' UTC',
        clockText: age === null ? '—' : clock.format((now - age) * 1000),
        ageText, statusText: ['LIVE', 'ACTIVE', 'SLOW', 'QUIET', 'STALE', 'NO DATA', 'NEW'][beatState],
        priceText: tradePrice(attrs?.price_usd),
        volumeText: volume === null ? '—' : usd.format(volume),
        buysText: count(top?.isBase ? trades?.buys : trades?.sells),
        sellsText: count(top?.isBase ? trades?.sells : trades?.buys),
      },
      numbers: { beatState },
    };
  }

  async tradeInsights(address: string) {
    const path = 'networks/solana/tokens/' + address;
    const [token, meta, prices, tradesRes] = await Promise.all([
      this.market.get(path, { include: 'top_pools' }).catch(() => null) as Promise<TokenResponse | null>,
      this.market.get(path + '/info').catch(() => null),
      this.market.simplePrice('usd-coin', 'usd').catch(() => null),
      this.market.get(path + '/trades').catch(() => null),
    ]);
    const info = meta?.data?.attributes;
    const top = token && rankedPools(token, address).find(({ pool, isBase }) =>
      (nonnegative(isBase ? pool.attributes?.base_token_price_usd : pool.attributes?.quote_token_price_usd) ?? 0) > 0);
    const pool = top?.pool.attributes;
    const trades = pool?.transactions?.h24;
    const usdc = prices?.['usd-coin'];
    const age = Date.now() / 1000 - Number(usdc?.last_updated_at);
    const score = nonnegative(info?.gt_score);
    return {
      usdcUsd: age >= -60 && age <= 300 ? nonnegative(usdc?.usd) : null,
      poolAddress: pool?.address ?? null,
      reserveUsd: top?.reserve ?? null,
      volume24hUsd: nonnegative(pool?.volume_usd?.h24),
      buys24h: nonnegative(top?.isBase ? trades?.buys : trades?.sells),
      sells24h: nonnegative(top?.isBase ? trades?.sells : trades?.buys),
      lastTrade: tradeTimestamp(token?.data?.attributes?.last_trade_timestamp) ?? latestTrade(tradesRes).timestamp,
      gtScore: score !== null && score <= 100 ? score : null,
      top10Pct: topTen(info?.holders),
      mintActive: authority(info?.mint_authority),
      freezeActive: authority(info?.freeze_authority),
      honeypot: typeof info?.is_honeypot === 'boolean' ? info.is_honeypot :
        info?.is_honeypot === 'yes' ? true : info?.is_honeypot === 'no' ? false : null,
    };
  }

  async cartPrices(mints: string[]) {
    const ids = [...new Set(mints)].slice(0, 6);
    if (!ids.length)
      return { items: [] };
    const result = await this.market.get('networks/solana/tokens/multi/' + ids.join(','));
    const rows = Array.isArray(result?.data) ? result.data : [];
    return {
      items: ids.map(mint => {
        const attrs = rows.find((row: any) => row?.attributes?.address === mint)?.attributes;
        const price = nonnegative(attrs?.price_usd);
        return { mint, symbol: attrs?.symbol ?? null, priceUsd: price && price > 0 ? price : null };
      })
    };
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
    let change = token.data?.attributes?.price_change_percentage?.h24;
    if (change == null || String(change).trim() === '') {
      const simple = typeof this.market.getV3 === 'function'
        ? await this.market.getV3('simple/token_price/solana', {
          contract_addresses: address,
          vs_currencies: 'usd',
          include_24hr_change: 'true',
        }).catch(() => null)
        : null;
      change = simple?.[address]?.usd_24h_change ?? null;
    }
    const changePct = change == null || String(change).trim() === '' ? NaN : Number(change);
    return {
      change24hPct: Number.isFinite(changePct) && changePct >= -100 ? changePct : null,
      poolAddress: selected?.pool.attributes?.address ?? null,
      poolPriceUsd: spot ?? null,
      referencePriceUsd: (nonnegative(reference) ?? 0) > 0 ? reference : null,
    };
  }

  async forToken(address: string, timeframe: PulseTimeframe, pet = false) {
    const path = 'networks/solana/tokens/' + address;
    const [token, info, trendingRanks] = await Promise.all([
      this.market.get(path, { include: 'top_pools' }) as Promise<TokenResponse>,
      this.market.get(path + '/info').catch((error: unknown) => {
        if (error instanceof HttpException && [403, 404].includes(error.getStatus())) return null;
        throw error;
      }),
      this.getTrendingByCoinId(),
    ]);
    const attributes = token.data?.attributes;
    if (!attributes || (token.data?.id && token.data.id !== 'solana_' + address)) {
      throw new NotFoundException('Solana token not found');
    }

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
    const top10Pct = topTen(infoAttrs?.holders);
    const mint = authority(infoAttrs?.mint_authority);
    const freeze = authority(infoAttrs?.freeze_authority);
    const hasMintRisk = mint === true;
    const hasFreezeRisk = freeze === true;
    const hasConcentrationRisk = top10Pct !== null && top10Pct >= 50;
    const isHoneypot = infoAttrs?.is_honeypot === 'yes' || infoAttrs?.is_honeypot === true;

    const refPrice = nonnegative(attributes.price_usd);
    const rawSpot = selected?.isBase
      ? selected?.pool.attributes?.base_token_price_usd
      : selected?.pool.attributes?.quote_token_price_usd;
    const spotPrice = nonnegative(rawSpot);
    const spreadBps = spotPrice !== null && spotPrice > 0 && refPrice !== null && refPrice > 0
      ? Math.round(((spotPrice - refPrice) / refPrice) * 10_000)
      : null;
    const absBps = spreadBps === null ? null : Math.abs(spreadBps);
    const priceFairnessState = absBps === null ? null : absBps <= 75 ? 0 : absBps <= 250 ? 1 : 2;
    function change(raw: unknown) {
      if (typeof raw !== 'number' && (typeof raw !== 'string' || !raw.trim()))
        return null;
      const n = Number(raw);
      return Number.isFinite(n) && n >= -100 ? n : null;
    }
    let h24ChangePct = change(attributes.price_change_percentage?.h24)
      ?? (selected?.isBase ? change(selected.pool.attributes?.price_change_percentage?.h24) : null);
    const coinId = attributes.coingecko_coin_id ?? infoAttrs?.coingecko_coin_id;
    let weeklyChangePct: number | null = null;
    let athChangePct: number | null = null;
    if (pet && typeof coinId === 'string' && /^[a-z0-9_-]+$/i.test(coinId)) {
      const rows = await this.market.getV3('coins/markets', {
        ids: coinId, vs_currency: 'usd', price_change_percentage: '7d',
      }).catch(() => null);
      const market = Array.isArray(rows) ? rows.find(row => row?.id === coinId) : null;
      weeklyChangePct = change(market?.price_change_percentage_7d_in_currency);
      athChangePct = change(market?.ath_change_percentage);
      h24ChangePct = h24ChangePct ?? change(market?.price_change_percentage_24h);
    }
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
    const trendingRank = trendingRanks.get(coinId) ?? null;
    return {
      tokenSymbol,
      mint: address,
      priceUsd: refPrice ?? spotPrice,
      transactions24h: h24Txns && selected
        ? (selected.isBase ? h24Txns : { buys: h24Txns.sells, sells: h24Txns.buys }) : null,
      noData: refPrice === null && spotPrice === null && !selected && !infoAttrs && h24ChangePct === null,
      gtScoreText: roundedGt === null ? 'GT —' : `GT ${roundedGt}`,
      gtScore: roundedGt,
      mintActive: mint,
      freezeActive: freeze,
      ...(pet ? { weeklyChangePct, athChangePct } : {}),
      timeframeText: timeframe,
      clockText: clock.format(new Date()),
      liquidityText: reserve === null ? '— LIQ' : `${usd.format(reserve)} LIQ`,
      mcapRatioText: liquidityRatio === null ? '— MCAP' : `${percentage.format(liquidityRatio)}% MCAP`,
      buysText: roundedBuys === null ? '— BUYS' : `${roundedBuys}% BUYS`,
      sellsText: roundedBuys === null ? '— SELLS' : `${100 - roundedBuys}% SELLS`,
      liquidityRatioPct: liquidityRatio === null ? null : Math.min(100, liquidityRatio),
      buyPressurePct: buyPressure,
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
      statusBadgeText: isHoneypot ? 'HIGH RISK' : (hasMintRisk || hasFreezeRisk || hasConcentrationRisk) ? 'ALERTS ACTIVE' : (mint === null || freeze === null || top10Pct === null || roundedGt === null) ? 'LIMITED DATA' : `GT ${roundedGt} · CLEAR`,
      mintStatusText: mint === null ? 'MINT · —' : hasMintRisk ? 'MINT · ACTIVE' : 'MINT · INACTIVE',
      freezeStatusText: freeze === null ? 'FREEZE · —' : hasFreezeRisk ? 'FREEZE · ACTIVE' : 'FREEZE · INACTIVE',
      whalePctText: top10Pct === null ? '-- TOP10' : `${Math.round(top10Pct)}% TOP10`,
      sentimentPct,
      crowdState,
      isBullish,
      isBearish,
      sentimentText: buyPressure === null ? "—" : `${sentimentPct}% ${isBullish ? 'BULLISH' : isBearish ? 'BEARISH' : 'NEUTRAL'}`,
      watchlistText: vol24hUsd !== null ? `${usd.format(vol24hUsd)} 24H VOL` : !h24Txns ? "— TXNS" : `${totalTxns24h.toLocaleString('en-US')} TXNS`,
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
