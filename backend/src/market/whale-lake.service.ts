import { BadGatewayException, Injectable } from '@nestjs/common';
import { canonicalWallet } from '../auth/signatures';
import { CoinGeckoClient } from './coingecko.client';

const network = 'networks/solana/';
const wrappedSol = 'So11111111111111111111111111111111111111112';
const mintPattern = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;
const hourMs = 60 * 60 * 1000;
const pageSize = 300;

type Position = { address: string; symbol?: string; image_url?: string; token_type?: string; value_usd?: string };
type Pool = { id: string; type: string; attributes?: { reserve_in_usd?: string } };
type MarketToken = {
  attributes: { address: string; symbol?: string; image_url?: string };
  relationships?: { top_pools?: { data?: { id: string }[] } };
};
type Observation = {
  block_timestamp?: string;
  volume_in_usd?: string;
  from_token_address?: string;
  to_token_address?: string;
  kind?: string;
  is_anomalous?: boolean;
};

function decimal(value: unknown): number | null {
  if (typeof value !== 'number' && (typeof value !== 'string' || !value.trim())) return null;
  const number = Number(value);
  return Number.isFinite(number) && number >= 0 ? number : null;
}

function concentration(response: any): number | null {
  const holders = response?.data?.attributes?.holders;
  if (!Array.isArray(holders) || !holders.length) return null;
  const percentages = holders.slice(0, 10).map(row => decimal(row?.percentage));
  if (percentages.some(value => value === null || value > 100)) return null;
  const sum = percentages.reduce<number>((total, value) => total + (value ?? 0), 0);
  return sum <= 100.1 ? Math.min(sum, 100) : null;
}

@Injectable()
export class WhaleLake {
  constructor(private readonly market: CoinGeckoClient) {}

  async forWallet(address: string) {
    const wallet = await this.market.get('wallets/' + canonicalWallet(address) + '/balances', {
      networks: 'solana',
    });
    const positions = wallet?.data?.attributes?.balances as Position[];
    if (!Array.isArray(positions)) throw new BadGatewayException('Wallet balances unavailable');
    const assets = new Map<string, Position>();
    for (const entry of positions.slice().sort((a, b) => (decimal(b.value_usd) ?? 0) - (decimal(a.value_usd) ?? 0))) {
      const mint = entry.token_type === 'native' ? wrappedSol : entry.address;
      if (mintPattern.test(mint) && (decimal(entry.value_usd) ?? 0) > 0 && !assets.has(mint)) assets.set(mint, entry);
      if (assets.size === 6) break;
    }
    if (!assets.size) return {
      emptyWallet: positions.length === 0, noData: positions.length !== 0, items: [],
    };
    return this.forMints([...assets.keys()], assets);
  }

  async forMints(requested: string[], positions = new Map<string, Position>()) {
    const mints = [...new Set(requested)].slice(0, 6);
    if (!mints.length) return { items: [] };
    const response = await this.market.get(network + 'tokens/multi/' + mints.join(','), { include: 'top_pools' });
    const tokens = new Map((response?.data as MarketToken[] ?? []).map(token => [token.attributes.address, token]));
    const pools = new Map((response?.included as Pool[] ?? []).filter(pool => pool.type === 'pool').map(pool => [pool.id, pool]));
    const now = Date.now();
    const items = await Promise.all(mints.map(async mint => {
      const token = tokens.get(mint);
      const asset = positions.get(mint);
      const pool = (token?.relationships?.top_pools?.data ?? [])
        .map(item => pools.get(item.id))
        .filter((item): item is Pool => !!item && item.id.startsWith('solana_') && mintPattern.test(item.id.slice(7)))
        .sort((a, b) => (decimal(b.attributes?.reserve_in_usd) ?? 0) - (decimal(a.attributes?.reserve_in_usd) ?? 0))[0];
      const reserve = decimal(pool?.attributes?.reserve_in_usd);
      const poolPath = pool ? network + 'pools/' + pool.id.slice(7) + '/' : null;
      const [holderData, trades, events] = await Promise.all([
        this.market.get(network + 'tokens/' + mint + '/top_holders').catch(() => null),
        poolPath ? this.recentEvents(poolPath + 'trades', now) : null,
        poolPath ? this.recentEvents(poolPath + 'liquidity_events', now) : null,
      ]);
      const top10Pct = concentration(holderData);
      const flow = trades?.reduce((result, trade) => {
        if (trade.is_anomalous) return result;
        const volume = decimal(trade.volume_in_usd) ?? 0;
        if (trade.to_token_address === mint) result.buy += volume;
        else if (trade.from_token_address === mint) result.sell += volume;
        return result;
      }, { buy: 0, sell: 0 });
      const netFlow1hPct = flow && reserve && reserve > 0 ? (flow.buy - flow.sell) * 100 / reserve : null;
      const sellPressurePct = flow && flow.buy + flow.sell > 0
        ? 100 * flow.sell / (flow.buy + flow.sell) : null;
      const removed = events?.reduce((total, event) => {
        const value = decimal(event.volume_in_usd) ?? 0;
        return total + (event.kind === 'remove' ? value : event.kind === 'add' ? -value : 0);
      }, 0);
      const liquidityPulled = reserve && reserve > 0 && removed !== undefined
        ? removed > 0.15 * reserve : null;
      const highConcentration = top10Pct !== null && top10Pct > 55;
      const heavyOutflow = netFlow1hPct !== null && netFlow1hPct < -15;
      const state = highConcentration || heavyOutflow || liquidityPulled ? 2
        : (top10Pct !== null && top10Pct >= 35) || (sellPressurePct !== null && sellPressurePct >= 65) ? 1
        : top10Pct === null ? 3 : 0;
      return {
        mint,
        symbol: token?.attributes.symbol || asset?.symbol || mint.slice(0, 5),
        imageUrl: token?.attributes.image_url || asset?.image_url || null,
        top10Pct, netFlow1hPct, sellPressurePct, liquidityPulled, state,
        signal: liquidityPulled ? 'liquidity' : heavyOutflow || state === 1 && sellPressurePct !== null && sellPressurePct >= 65
          ? 'sell' : netFlow1hPct !== null && netFlow1hPct > 15 ? 'buy' : null,
      };
    }));
    return { items };
  }

  private async recentEvents(path: string, now: number): Promise<Observation[] | null> {
    const oldest = now - hourMs;
    const rows: Observation[] = [];
    let cursor: string | null = null;
    try {
      for (let page = 0; page < 3; page++) {
        const response = await this.market.get(path, cursor ? { per_page: String(pageSize), cursor } : { per_page: String(pageSize) });
        if (!Array.isArray(response?.data)) return null;
        let reachedStart = false;
        for (const item of response.data) {
          const entry = item?.attributes as Observation | undefined;
          const time = Date.parse(entry?.block_timestamp ?? '');
          if (time < oldest) reachedStart = true;
          else if (entry && time >= oldest && time <= now) rows.push(entry);
        }
        cursor = response.meta?.next_cursor ?? null;
        if (reachedStart || !cursor && response.data.length < pageSize) return rows;
        if (!cursor) return null;
      }
    } catch {
      // Some networks or DEXs do not supply liquidity events.
    }
    // An incomplete hour can give the wrong direction during high-volume periods.
    return null;
  }
}
