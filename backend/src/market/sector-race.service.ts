import { Injectable } from '@nestjs/common';
import { CoinGeckoClient } from './coingecko.client';

const SECTOR_SPECS = [
  { id: 'real-world-assets-rwa', symbol: 'RWA', defaultTop: 'ONDO' },
  { id: 'artificial-intelligence', symbol: 'AI', defaultTop: 'TAO' },
  { id: 'meme-token', symbol: 'MEMES', defaultTop: 'DOGE' },
  { id: 'depin', symbol: 'DEPIN', defaultTop: 'RENDER' },
];

@Injectable()
export class SectorRaceService {
  private cache: { expiresAt: number; payload: any } | null = null;

  constructor(private readonly client: CoinGeckoClient) {}

  async getRace() {
    if (this.cache && this.cache.expiresAt > Date.now()) {
      return this.cache.payload;
    }

    const raw = await this.client.getV3('coins/categories').catch(() => null);
    const byId = new Map<string, any>();
    if (Array.isArray(raw)) {
      for (const row of raw) {
        if (typeof row?.id === 'string') byId.set(row.id, row);
      }
    }

    const rows = SECTOR_SPECS.map((spec) => {
      const cat = byId.get(spec.id);
      const change = Number(cat?.market_cap_change_24h);
      const pct = Number.isFinite(change) ? change : 0;
      const topCoinUrl = Array.isArray(cat?.top_3_coins) ? String(cat.top_3_coins[0] ?? '') : '';
      const coinFromUrl = topCoinUrl
        ? topCoinUrl.split('/').pop()?.split('.')[0]?.replace(/[_-].*/, '').toUpperCase()
        : '';
      const topToken = coinFromUrl && coinFromUrl.length >= 2 && coinFromUrl.length <= 6
        ? coinFromUrl
        : spec.defaultTop;
      const progress = Math.max(12, Math.min(96, Math.round(50 + pct * 4.5)));
      const state = pct >= 2 ? 0 : pct <= -2 ? 2 : 1;

      return {
        symbol: spec.symbol,
        pct,
        pctText: `${pct >= 0 ? '+' : '−'}${Math.abs(pct).toFixed(1)}%`,
        topToken,
        progress,
        state,
      };
    });

    let leaderIdx = 0;
    for (let i = 1; i < rows.length; i++) {
      if (rows[i].pct > rows[leaderIdx].pct) leaderIdx = i;
    }
    const leader = rows[leaderIdx];
    const spread = Math.max(...rows.map((r) => r.pct)) - Math.min(...rows.map((r) => r.pct));

    const payload = {
      headerTitle: 'SECTOR RACE',
      leaderText: `${leader.symbol} LEADS`,
      sourceText: 'COINGECKO DATA',
      alignmentState: spread >= 6 ? 2 : spread >= 2 ? 1 : 0,
      leaderSlot: leaderIdx + 1,
      slots: rows,
    };

    this.cache = { expiresAt: Date.now() + 5 * 60_000, payload };
    return payload;
  }
}
