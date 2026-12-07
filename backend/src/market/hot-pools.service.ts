import { Injectable } from '@nestjs/common';
import { CoinGeckoClient } from './coingecko.client';

type Resource = {
  id: string;
  attributes?: {
    address?: string;
    name?: string;
    symbol?: string;
    image_url?: string;
    pool_created_at?: string;
    reserve_in_usd?: string;
    volume_usd?: { h1?: string; h6?: string };
  };
  relationships?: { base_token?: { data?: { id: string } } };
};

const money = new Intl.NumberFormat('en-US', {
  style: 'currency', currency: 'USD', notation: 'compact', maximumFractionDigits: 1,
});
const clock = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'UTC', hour: '2-digit', minute: '2-digit',
});

function amount(value: unknown): number | null {
  if (typeof value !== 'number' && (typeof value !== 'string' || !value.trim())) return null;
  const number = Number(value);
  return Number.isFinite(number) && number >= 0 ? number : null;
}

@Injectable()
export class HotPoolsService {
  constructor(private readonly market: CoinGeckoClient) {}

  async marquee() {
    const response = await this.market.get('pools/megafilter', {
      networks: 'solana',
      sort: 'h6_trending',
      reserve_in_usd_min: '25000',
      pool_created_hour_max: '48',
      include: 'base_token',
    }) as { data?: Resource[]; included?: Resource[] };
    const tokens = new Map((response.included ?? []).map(token => [token.id, token.attributes]));
    const now = Date.now();
    const candidates = (response.data ?? []).flatMap(pool => {
      const attrs = pool.attributes;
      const base = pool.relationships?.base_token?.data?.id;
      if (!attrs?.address || !base?.startsWith('solana_')) return [];
      const reserve = amount(attrs.reserve_in_usd);
      const age = (now - Date.parse(attrs.pool_created_at ?? '')) / 3_600_000;
      if (reserve === null || reserve < 25_000 || !Number.isFinite(age) || age < 0 || age > 48) return [];
      const h1 = amount(attrs.volume_usd?.h1);
      const h6 = amount(attrs.volume_usd?.h6);
      const token = tokens.get(base);
      return [{
        poolAddress: attrs.address,
        tokenMint: token?.address ?? base.slice('solana_'.length),
        imageUrl: token?.image_url ?? null,
        symbol: token?.symbol?.trim() || attrs.name?.split(' / ')[0]?.trim() || base.slice(7, 13),
        metric: `${h6 === null ? '—' : money.format(h6)} · ${age < 1 ? '<1' : Math.floor(age)}H`,
        isPopping: age < 6 || Math.max(h1 ?? 0, h6 ?? 0) > 2 * reserve,
        h6VolumeUsd: h6,
      }];
    });
    const slots = candidates.sort((a, b) => (b.h6VolumeUsd ?? -1) - (a.h6VolumeUsd ?? -1)).slice(0, 6);
    return {
      marqueeTitle: 'HOT POOLS · NOW SHOWING',
      clockText: clock.format(now),
      hotCountText: `${slots.filter(pool => pool.isPopping).length} POPPING`,
      slots,
    };
  }
}
