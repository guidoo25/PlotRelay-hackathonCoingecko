import { HttpException, Injectable, NotFoundException } from '@nestjs/common';
import { CoinGeckoClient } from './coingecko.client';

const transactionWindows = { '5M': 'm5', '1H': 'h1', '24H': 'h24' } as const;
export type PulseTimeframe = keyof typeof transactionWindows;
type TransactionWindow = (typeof transactionWindows)[PulseTimeframe];
type Transactions = { buys?: number; sells?: number };
type Relationship = { data?: { id?: string } };

type TokenResponse = {
  data?: { attributes?: { symbol?: string; market_cap_usd?: string | null; image_url?: string; price_usd?: string | null } };
  included?: {
    type: string;
    attributes?: {
      address?: string;
      reserve_in_usd?: string;
      base_token_price_usd?: string;
      quote_token_price_usd?: string;
      transactions?: Partial<Record<TransactionWindow, Transactions>>;
    };
    relationships?: { base_token?: Relationship; quote_token?: Relationship };
  }[];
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
  constructor(private readonly market: CoinGeckoClient) {}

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
    const [token, info] = await Promise.all([
      this.market.get(path, { include: 'top_pools' }) as Promise<TokenResponse>,
      this.market.get(path + '/info').catch((error: unknown) => {
        if (error instanceof HttpException && [403, 404].includes(error.getStatus())) return null;
        throw error;
      }),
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
    const gtScore = nonnegative(info?.data?.attributes?.gt_score);

    return {
      tokenSymbol: attributes.symbol?.trim() || address.slice(0, 6),
      gtScoreText: gtScore === null ? 'GT —' : `GT ${Math.round(Math.min(100, gtScore))}`,
      timeframeText: timeframe,
      clockText: clock.format(new Date()),
      liquidityText: reserve === null ? '— LIQ' : `${usd.format(reserve)} LIQ`,
      mcapRatioText: liquidityRatio === null ? '— MCAP' : `${percentage.format(liquidityRatio)}% MCAP`,
      buysText: roundedBuys === null ? '— BUYS' : `${roundedBuys}% BUYS`,
      sellsText: roundedBuys === null ? '— SELLS' : `${100 - roundedBuys}% SELLS`,
      liquidityRatioPct: Math.min(100, liquidityRatio ?? 0),
      buyPressurePct: buyPressure ?? 0,
      isLowLiquidity: (reserve !== null && reserve < 15_000) || (liquidityRatio !== null && liquidityRatio < 1),
      isHeavyDump: buyPressure !== null && buyPressure < 35,
      imageUrl: attributes.image_url ?? null,
      poolAddress: selected?.pool.attributes?.address ?? null,
      hasLiquidityRatio: liquidityRatio !== null,
      hasTradePressure: buyPressure !== null,
    };
  }
}
