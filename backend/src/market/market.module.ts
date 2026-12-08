import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Controller, Get, Module, Param, Query } from '@nestjs/common';
import { IsIn, IsOptional, IsString, Length, Matches } from 'class-validator';
import { canonicalWallet } from '../auth/signatures';
import { SolanaRpcClient } from './solana-rpc.client';
import { WalletOrderFlow } from './wallet-order-flow.service';
import { WalletSources } from './wallet-sources.service';
import { CoinGeckoClient } from './coingecko.client';
import { TokenPulse, type PulseTimeframe } from './token-pulse.service';
import { HotPoolsService } from './hot-pools.service';
import { NewsFlashService } from './news-flash.service';

const poolPattern = '[1-9A-HJ-NP-Za-km-z]{32,44}';
class Pool { @Matches(new RegExp('^' + poolPattern + '$')) address!: string; }
class Compare { @Matches(new RegExp('^' + poolPattern + '(,' + poolPattern + '){0,11}$')) addresses!: string; }
class Search { @IsString() @Length(1, 100) q!: string; }
class Period { @IsOptional() @IsIn(['minute', 'hour', 'day']) timeframe?: string; }
class TokenPulseQuery { @IsOptional() @IsIn(['5M', '1H', '24H']) timeframe?: PulseTimeframe; }
class MoodQuery {
  @IsOptional() @IsIn(['bullish', 'bearish', 'neutral']) mood?: 'bullish' | 'bearish' | 'neutral';
  @IsOptional() @IsString() @Length(1, 128) seed?: string;
}
class RwasQuery {
  @IsOptional() @IsString() @Length(1, 64) category?: string;
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '(,' + poolPattern + '){0,11}$')) addresses?: string;
}
class NewsFlashQuery {
  @IsOptional() @IsString() @Length(1, 64) coin_id?: string;
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '$')) wallet?: string;
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '$')) mint?: string;
}

function stableIndex(seed: string, size: number): number {
  let hash = 2166136261;
  for (let i = 0; i < seed.length; i++) {
    hash ^= seed.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0) % size;
}

@Controller('market')
class MarketController {
  constructor(
    private readonly client: CoinGeckoClient,
    private readonly sources: WalletSources,
    private readonly orderFlow: WalletOrderFlow,
    private readonly tokenPulse: TokenPulse,
    private readonly hotPools: HotPoolsService,
    private readonly newsFlash: NewsFlashService,
  ) { }
  @Get('tokens/:address/price-comparison')
  priceComparison(@Param() token: Pool) {
    return this.tokenPulse.priceComparison(token.address);
  }
  @Get('tokens/:address/pulse') pulse(@Param() token: Pool, @Query() query: TokenPulseQuery) {
    return this.tokenPulse.forToken(token.address, query.timeframe ?? '1H');
  }
  @Get('pools') async pools() {
    return this.attachPoolImages(await this.client.get('networks/solana/pools', { include: 'base_token' }));
  }
  @Get('pools/hot-marquee') hotMarquee() {
    return this.hotPools.marquee();
  }
  @Get('search') async search(@Query() query: Search) {
    return this.attachPoolImages(await this.client.get('search/pools', { network: 'solana', query: query.q, include: 'base_token' }));
  }
  private attachPoolImages(res: any) {
    const images = new Map<string, string>();
    for (const item of res?.included ?? []) {
      if (item?.id && item?.attributes?.image_url) images.set(item.id, item.attributes.image_url);
    }
    for (const pool of res?.data ?? []) {
      const tokenId = pool?.relationships?.base_token?.data?.id;
      const url = tokenId ? images.get(tokenId) : undefined;
      if (url && pool?.attributes) pool.attributes.image_url = url;
    }
    return res;
  }
  @Get('compare') compare(@Query() query: Compare) {
    return this.client.get('networks/solana/pools/multi/' + query.addresses);
  }
  @Get('pools/:address/ohlcv') candles(@Param() pool: Pool, @Query() query: Period) {
    return this.client.get('networks/solana/pools/' + pool.address + '/ohlcv/' + (query.timeframe || 'hour'),
      { aggregate: '1', limit: '168', currency: 'usd', token: 'base' });
  }
  @Get('wallets/:address')
  async wallet(@Param() wallet: Pool) {
    const result = await this.client.get('wallets/' + canonicalWallet(wallet.address) + '/balances', { networks: 'solana' });
    const balances: { address: string; token_type?: string; image_url?: string }[] =
      result?.data?.attributes?.balances ?? [];
    const mintOf = (asset: typeof balances[number]) => asset.token_type === 'native'
      ? 'So11111111111111111111111111111111111111112' : asset.address;
    const validMint = new RegExp('^' + poolPattern + '$');
    const mints = [...new Set(balances.map(mintOf).filter(mint => validMint.test(mint)))].slice(0, 60);
    const logos = new Map<string, string>();
    for (let start = 0; start < mints.length; start += 30) {
      const metadata = await this.client.get('networks/solana/tokens/multi/' + mints.slice(start, start + 30).join(','))
        .catch(() => null);
      for (const { attributes } of metadata?.data ?? []) {
        if (typeof attributes?.image_url === 'string') logos.set(attributes.address, attributes.image_url);
      }
    }
    for (const asset of balances) asset.image_url = logos.get(mintOf(asset));
    return result;
  }
  @Get('wallets/:address/pnl') pnl(@Param() wallet: Pool) {
    return this.sources.pnl(wallet.address);
  }
  @Get('wallets/:address/protection') protection(@Param() wallet: Pool) {
    return this.sources.protection(wallet.address);
  }
  @Get('wallets/:address/xray') xray(@Param() wallet: Pool) {
    return this.sources.xray(wallet.address);
  }
  @Get('wallets/:address/order-flow') flow(@Param() wallet: Pool) {
    return this.orderFlow.forWallet(wallet.address);
  }
  @Get('wallets/:address/staking') staking(@Param() wallet: Pool) {
    return this.sources.staking(wallet.address);
  }
  private solanaMintsCache: { expiresAt: number; byId: Map<string, string> } | null = null;

  private async getSolanaMintsByCoinId(): Promise<Map<string, string>> {
    if (this.solanaMintsCache && this.solanaMintsCache.expiresAt > Date.now()) {
      return this.solanaMintsCache.byId;
    }
    const list = await this.client.getV3('coins/list', { include_platform: 'true' }).catch(() => null);
    const byId = new Map<string, string>();
    if (Array.isArray(list)) {
      for (const coin of list) {
        const sol = coin?.platforms?.solana;
        if (typeof coin?.id === 'string' && typeof sol === 'string' && sol.length > 0) {
          byId.set(coin.id, sol);
        }
      }
    }
    this.solanaMintsCache = { expiresAt: Date.now() + 60 * 60 * 1000, byId };
    return byId;
  }

  @Get('rwas')
  async rwas(@Query() query: RwasQuery) {
    let targets: { ticker: string; address: string; fallbackPrice: number | null; fallbackImage: string | null }[] = [];
    if (query.addresses) {
      targets = query.addresses.split(',').map((address) => ({
        ticker: address.slice(0, 6),
        address,
        fallbackPrice: null,
        fallbackImage: null,
      }));
    } else {
      const category = query.category || 'xstocks-ecosystem';
      const [markets, mintsById] = await Promise.all([
        this.client.getV3('coins/markets', {
          vs_currency: 'usd',
          category,
          order: 'market_cap_desc',
          per_page: '20',
        }).catch(() => []),
        this.getSolanaMintsByCoinId(),
      ]);
      if (Array.isArray(markets)) {
        for (const coin of markets) {
          const address = mintsById.get(coin?.id);
          if (!address) continue;
          targets.push({
            ticker: String(coin.symbol || coin.id).toUpperCase(),
            address,
            fallbackPrice: typeof coin.current_price === 'number' ? coin.current_price : null,
            fallbackImage: typeof coin.image === 'string' ? coin.image : null,
          });
          if (targets.length >= 8) break;
        }
      }
    }

    if (targets.length === 0) return { items: [] };

    const [multi, rwaMarkets] = await Promise.all([
      this.client.get('networks/solana/tokens/multi/' + targets.map((s) => s.address).join(',')).catch(() => null),
      this.client.getV3('rwas/markets', { per_page: '100' }).catch(() => null),
    ]);
    const byAddr = new Map<string, any>();
    for (const item of multi?.data ?? []) {
      const attrs = item?.attributes;
      if (typeof attrs?.address === 'string') byAddr.set(attrs.address, attrs);
    }
    const rwaBySymbol = new Map<string, number>();
    if (Array.isArray(rwaMarkets)) {
      for (const row of rwaMarkets) {
        const sym = typeof row?.symbol === 'string' ? row.symbol.toUpperCase() : '';
        const price = Number(row?.current_price);
        if (sym && Number.isFinite(price) && price > 0) rwaBySymbol.set(sym, price);
      }
    }
    const items = targets.map((stock) => {
      const attrs = byAddr.get(stock.address);
      const ticker = typeof attrs?.symbol === 'string' && attrs.symbol.trim()
        ? attrs.symbol.trim()
        : stock.ticker;
      const solanaPrice = Number(attrs?.price_usd ?? stock.fallbackPrice);
      const h24 = Number(attrs?.price_change_percentage?.h24 ?? 0);
      const baseSym = ticker.replace(/x$/i, '').toUpperCase();
      const rwaRef = rwaBySymbol.get(ticker.toUpperCase()) ?? rwaBySymbol.get(baseSym) ?? null;
      const refPrice = rwaRef ?? (Number.isFinite(solanaPrice) && solanaPrice > 0 && 100 + h24 > 0
        ? solanaPrice / (1 + h24 / 100)
        : null);
      const spreadPct =
        Number.isFinite(solanaPrice) && refPrice && refPrice > 0
          ? ((solanaPrice - refPrice) / refPrice) * 100
          : 0;
      return {
        ticker,
        address: stock.address,
        priceUsd: Number.isFinite(solanaPrice) ? solanaPrice : null,
        referencePriceUsd: refPrice,
        spreadPct: Number(spreadPct.toFixed(2)),
        isPremium: spreadPct >= 0,
        imageUrl: typeof attrs?.image_url === 'string' ? attrs.image_url : stock.fallbackImage,
      };
    });
    return { items };
  }
  @Get('tokens/:address/ohlcv')
  tokenCandles(@Param() token: Pool) {
    const mint = canonicalWallet(token.address);
    return this.client.get('networks/solana/tokens/' + mint + '/ohlcv/hour', {
      aggregate: '4', limit: '42', currency: 'usd',
    });
  }
  @Get('mood-sticker')
  async moodSticker(@Query() query: MoodQuery) {
    const mood = query.mood || 'neutral';
    const entries: { id: string; label: string; glyph?: string; ext?: string; moods?: string[] }[] = JSON.parse(
      await readFile(join(__dirname, '../../stickers/catalog.json'), 'utf8'),
    );
    const candidates = entries.filter(entry => entry.moods?.includes(mood));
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
  @Get('news-flash')
  getNewsFlash(@Query() query: NewsFlashQuery) {
    return this.newsFlash.getFlash({
      coinId: query.coin_id,
      wallet: query.wallet,
      mint: query.mint,
    });
  }
}
@Module({ controllers: [MarketController], providers: [CoinGeckoClient, SolanaRpcClient, WalletSources, WalletOrderFlow, TokenPulse, HotPoolsService, NewsFlashService], exports: [CoinGeckoClient] })
export class MarketModule { }
