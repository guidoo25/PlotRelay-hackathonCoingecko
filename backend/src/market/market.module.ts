import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Controller, Get, Module, Param, Query } from '@nestjs/common';
import { IsIn, IsOptional, IsString, Length, Matches } from 'class-validator';
import { CoinGeckoClient } from './coingecko.client';

const poolPattern = '[1-9A-HJ-NP-Za-km-z]{32,44}';
class Pool { @Matches(new RegExp('^'+poolPattern+'$')) address!: string; }
class Compare { @Matches(new RegExp('^'+poolPattern+'(,'+poolPattern+'){0,11}$')) addresses!: string; }
class Search { @IsString() @Length(1,100) q!: string; }
class Period { @IsOptional() @IsIn(['minute','hour','day']) timeframe?: string; }
class MoodQuery {
  @IsOptional() @IsIn(['bullish','bearish','neutral']) mood?: 'bullish' | 'bearish' | 'neutral';
  @IsOptional() @IsString() @Length(1,128) seed?: string;
}

function stableIndex(seed: string, size: number): number {
  let hash = 2166136261;
  for (let i = 0; i < seed.length; i++) {
    hash ^= seed.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0) % size;
}

const MOOD_BUCKETS: Record<'bullish' | 'bearish' | 'neutral', string[]> = {
  bullish: [
    'rocket-v1',
    'stonks-v1',
    'wall-street-bull-v1',
    'ronnie-coleman-v1',
    'light-weight-baby-v1',
    'chart-up-v1',
    'flame-v1',
    'diamond-v1',
  ],
  bearish: [
    'this-is-fine-v1',
    'chart-down-v1',
    'cobweb-v1',
    'wojak-v1',
    'trump-v1',
  ],
  neutral: [
    'do-something-v1',
    'luka-doncic-v1',
    'jensen-huang-v1',
    'pepe-v1',
    'orbit-v1',
    'coingecko-v1',
  ],
};

@Controller('market')
class MarketController {
  constructor(private readonly client: CoinGeckoClient) {}
  @Get('pools') pools() { return this.client.get('networks/solana/pools'); }
  @Get('search') search(@Query() query: Search) {
    return this.client.get('search/pools',{ network:'solana', query:query.q });
  }
  @Get('compare') compare(@Query() query: Compare) {
    return this.client.get('networks/solana/pools/multi/'+query.addresses);
  }
  @Get('pools/:address/ohlcv') candles(@Param() pool: Pool,@Query() query: Period) {
    return this.client.get('networks/solana/pools/'+pool.address+'/ohlcv/'+(query.timeframe || 'hour'),
      { aggregate:'1', limit:'168', currency:'usd', token:'base' });
  }
  @Get('mood-sticker')
  async moodSticker(@Query() query: MoodQuery) {
    const mood = query.mood || 'neutral';
    const entries: { id: string; label: string; glyph?: string; ext?: string }[] = JSON.parse(
      await readFile(join(__dirname, '../../stickers/catalog.json'), 'utf8'),
    );
    const byId = new Map(entries.map((e) => [e.id, e]));
    const candidates = MOOD_BUCKETS[mood].map((id) => byId.get(id)).filter((e): e is NonNullable<typeof e> => Boolean(e));
    const pool = candidates.length > 0 ? candidates : entries;
    const index = query.seed
      ? stableIndex(query.seed, pool.length)
      : Math.floor(Math.random() * pool.length);
    const chosen = pool[index];
    const ext = chosen.ext || 'png';
    return {
      id: chosen.id,
      label: chosen.label,
      glyph: chosen.glyph,
      mood,
      assetUrl: `sticker-assets/${chosen.id}.${ext}`,
    };
  }
}
@Module({controllers:[MarketController],providers:[CoinGeckoClient],exports:[CoinGeckoClient]})
export class MarketModule {}
