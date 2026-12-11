export type RadarPool = {
  attributes?: {
    address?: string; base_token_price_usd?: string; reserve_in_usd?: string;
    price_change_percentage?: { h24?: string };
    transactions?: { h24?: { buys?: number; sells?: number } };
  };
  relationships?: { base_token?: { data?: { id?: string } } };
};

type RadarToken = {
  address?: string; symbol?: string; image_url?: string;
  gt_score?: unknown; mint_authority?: string; freeze_authority?: string; is_honeypot?: string;
};

const mintPattern = /^solana_([1-9A-HJ-NP-Za-km-z]{32,44})$/;
const money = new Intl.NumberFormat('en-US', {
  style: 'currency', currency: 'USD', notation: 'compact', maximumFractionDigits: 1,
});
function finite(value: unknown): number | null {
  if (typeof value !== 'number' && (typeof value !== 'string' || !value.trim())) return null;
  const n = Number(value);
  return Number.isFinite(n) ? n : null;
}

export function rankRadarPools(pools: RadarPool[]) {
  const bestByMint = new Map<string, {
    mint: string; poolAddress: string; liquidity: number; price: number; h24: number; buyPct: number;
  }>();
  for (const pool of pools) {
    const a = pool.attributes;
    const mint = mintPattern.exec(pool.relationships?.base_token?.data?.id ?? '')?.[1];
    const liquidity = finite(a?.reserve_in_usd);
    const price = finite(a?.base_token_price_usd);
    const h24 = finite(a?.price_change_percentage?.h24);
    const buys = a?.transactions?.h24?.buys;
    const sells = a?.transactions?.h24?.sells;
    if (!mint || !a?.address || liquidity === null || liquidity < 25_000 ||
        price === null || price <= 0 || h24 === null || buys === undefined ||
        sells === undefined || !Number.isSafeInteger(buys) || !Number.isSafeInteger(sells) ||
        buys < 0 || sells < 0 || buys + sells < 20) continue;
    const buyPct = buys / (buys + sells) * 100;
    if (buyPct < 55 || (bestByMint.get(mint)?.liquidity ?? -1) >= liquidity) continue;
    bestByMint.set(mint, { mint, poolAddress: a.address, liquidity, price, h24, buyPct });
  }
  return [...bestByMint.values()].sort((a, b) => b.buyPct - a.buyPct || b.liquidity - a.liquidity || a.mint.localeCompare(b.mint));
}

const tokenPrice = new Intl.NumberFormat('en-US', {
  style: 'currency', currency: 'USD', maximumSignificantDigits: 4,
});

export function verifiedRadarTarget(pool: ReturnType<typeof rankRadarPools>[number], token?: RadarToken) {
  const gt = finite(token?.gt_score);
  if (!token || token.address !== pool.mint || gt === null || gt < 70 || gt > 100 ||
      token.mint_authority !== 'no' || token.freeze_authority !== 'no' || token.is_honeypot === 'yes') return null;
  const priceText = tokenPrice.format(pool.price) + ' · ' + (pool.h24 >= 0 ? '+' : '') + pool.h24.toFixed(1) + '%';
  return {
    tokenMint: pool.mint,
    poolAddress: pool.poolAddress,
    symbol: token.symbol?.trim().slice(0, 12) || pool.mint.slice(0, 5),
    imageUrl: token.image_url ?? null,
    priceText,
    scoreText: 'GT ' + Math.floor(gt) + ' · ' + Math.round(pool.buyPct) + '% BUYS',
    liqText: 'LIQ ' + money.format(pool.liquidity),
    state: pool.h24 >= 5 && pool.buyPct >= 65 ? 0 : pool.h24 >= 0 && pool.buyPct >= 60 ? 1 : 2,
  };
}
