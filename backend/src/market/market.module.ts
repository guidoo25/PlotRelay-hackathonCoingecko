import { PassModule, CatalogPass } from '../premium/pass';
import { dynamicFrame } from '../visualizations/dynamic-rives';
import { forWalletRive } from './rive-empty-wallet';
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Body, Controller, Get, Header, Headers, Module, Param, Post, Query, UseGuards } from '@nestjs/common';
import { IsIn, IsObject, IsOptional, IsString, Length, Matches } from 'class-validator';
import { AuthModule } from '../auth/auth.module';
import { MarketAuthGuard } from '../auth/wallet';
import { canonicalWallet } from '../auth/signatures';
import { SolanaRpcClient } from './solana-rpc.client';
import { WhaleLake } from './whale-lake.service';
import { WalletOrderFlow } from './wallet-order-flow.service';
import { WalletSources } from './wallet-sources.service';
import { CoinGeckoClient } from './coingecko.client';
import { TokenPulse, type PulseTimeframe } from './token-pulse.service';
import { HotPoolsService } from './hot-pools.service';
import { NewsFlashService } from './news-flash.service';
import { ShedGeckoService } from './shedgecko.service';
import { RwaVaultService } from './rwa-vault.service';
import { SectorRaceService } from './sector-race.service';
import { JupiterService } from './jupiter.service';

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
class MintsQuery {
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '(,' + poolPattern + '){0,14}$')) mints?: string;
}
class RichWalletQuery extends MintsQuery {
  @IsOptional() @IsIn(['7d']) period?: '7d';
}
class OpportunitiesQuery {
  @Matches(new RegExp('^' + poolPattern + '$')) wallet!: string;
}
class DynamicQuery {
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '(,' + poolPattern + '){0,5}$')) mints?: string;
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '$')) wallet?: string;
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '$')) mint?: string;
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '$')) pool?: string;
}
class NewsFlashQuery {
  @IsOptional() @IsString() @Length(1, 64) coin_id?: string;
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '$')) wallet?: string;
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '$')) mint?: string;
}
class RwaVaultQuery {
  @IsOptional() @IsString() @Length(1, 24) symbol?: string;
  @IsOptional() @IsString() @Length(1, 64) mint?: string;
}
class JupiterQuoteQuery {
  @IsOptional() @Matches(new RegExp('^' + poolPattern + '$')) inputMint?: string;
  @Matches(new RegExp('^' + poolPattern + '$')) outputMint!: string;
  @Matches(/^[1-9][0-9]{0,18}$/) amount!: string;
  @IsOptional() @Matches(/^[0-9]{1,4}$/) slippageBps?: string;
}
class JupiterSwapBody {
  @Matches(new RegExp('^' + poolPattern + '$')) userPublicKey!: string;
  @IsObject() quoteResponse!: Record<string, unknown>;
}

function stableIndex(seed: string, size: number): number {
  let hash = 2166136261;
  for (let i = 0; i < seed.length; i++) {
    hash ^= seed.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0) % size;
}

@UseGuards(MarketAuthGuard)
@Controller('market')
class MarketController {
  constructor(
    private readonly client: CoinGeckoClient,
    private readonly sources: WalletSources,
    private readonly orderFlow: WalletOrderFlow,
    private readonly whaleLake: WhaleLake,
    private readonly tokenPulse: TokenPulse,
    private readonly hotPools: HotPoolsService,
    private readonly newsFlash: NewsFlashService,
    private readonly shedGecko: ShedGeckoService,
    private readonly rwaVault: RwaVaultService,
    private readonly sectorRace: SectorRaceService,
    private readonly jupiter: JupiterService,
    private readonly pass: CatalogPass,
  ) { }
  private monitor?: NodeJS.Timeout;
  onModuleInit() {
    this.monitor = setInterval(() => {
      console.info('Market usage', { jupiter: this.jupiter.stats(), coinGecko: this.client.stats() });
    }, 60_000).unref();
  }
  onModuleDestroy() { clearInterval(this.monitor); }

  @Get('tokens/:address/price-comparison')
  priceComparison(@Param() token: Pool) {
    return this.tokenPulse.priceComparison(token.address);
  }
  @Get('tokens/:address/trade-insights')
  tradeInsights(@Param() token: Pool) {
    return this.tokenPulse.tradeInsights(token.address);
  }
  @Get('tokens/:address/holders') holders(@Param() token: Pool) {
    return this.sources.holders(token.address);
  }
  @Get('tokens/:address/pulse') pulse(@Param() token: Pool, @Query() query: TokenPulseQuery) {
    return this.tokenPulse.forPoolOrToken(token.address, query.timeframe ?? '1H');
  }
  @Get('tokens/rich') richTokens(@Query() query: MintsQuery) {
    const mints = query.mints ? query.mints.split(',') : [];
    return this.sources.richInsights(undefined, mints);
  }
  @Get('pools') async pools() {
    return this.attachPoolImages(await this.client.get('networks/solana/pools', { include: 'base_token' }));
  }
  @Get('pools/buy-radar') buyRadar() {
    return this.hotPools.buyRadar();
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
  @Get('opportunities') opportunities(@Query() query: OpportunitiesQuery) {
    return this.sources.opportunities(query.wallet);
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
  @Get('wallets/:address/whale-lake')
  async whaleLakeWallet(@Param() wallet: Pool) {
    return forWalletRive(await this.whaleLake.forWallet(wallet.address));
  }
  @Get('tokens/whale-lake')
  whaleLakeTokens(@Query() query: MintsQuery) {
    return this.whaleLake.forMints(query.mints?.split(',') ?? []);
  }
  @Get('wallets/:address/rich') async richWallet(@Param() wallet: Pool, @Query() query: RichWalletQuery) {
    const mints = query.mints ? query.mints.split(',') : undefined;
    const snapshot = await this.sources.richInsights(wallet.address, mints, query.period);
    // Weekly P&L already supports empty arrays. Never add a custom token.
    return mints || query.period ? snapshot : forWalletRive(snapshot);
  }
  @Get('wallets/:address/pnl-days') pnlDays(@Param() wallet: Pool) {
    return this.sources.pnlDays(wallet.address);
  }
  @Get('wallets/:address/pnl-contribution') pnlContribution(@Param() wallet: Pool) {
    return this.sources.richInsights(wallet.address);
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
    let targets: { ticker: string; address: string; fallbackPrice: number | null; fallbackH24: number; fallbackImage: string | null }[] = [];
    if (query.addresses) {
      targets = query.addresses.split(',').map((address) => ({
        ticker: address.slice(0, 6),
        address,
        fallbackPrice: null,
        fallbackH24: 0,
        fallbackImage: null,
      }));
    } else {
      const category = query.category || 'xstocks-ecosystem';
      const [markets, mintsById] = await Promise.all([
        this.client.getV3('coins/markets', {
          vs_currency: 'usd',
          category,
          order: 'market_cap_desc',
          per_page: '40',
        }).catch(() => []),
        this.getSolanaMintsByCoinId(),
      ]);
      if (Array.isArray(markets)) {
        const preferredOrder = ['NVDAX', 'TSLAX', 'GOOGLX', 'MSTRX', 'AAPLX', 'AMZNX', 'METAX', 'COINX'];
        const candidates = markets
          .map((coin) => {
            const address = mintsById.get(coin?.id);
            if (!address) return null;
            return {
              ticker: String(coin.symbol || coin.id).toUpperCase(),
              address,
              fallbackPrice: typeof coin.current_price === 'number' ? coin.current_price : null,
              fallbackH24: typeof coin.price_change_percentage_24h === 'number' ? coin.price_change_percentage_24h : 0,
              fallbackImage: typeof coin.image === 'string' ? coin.image : null,
            };
          })
          .filter((x): x is NonNullable<typeof x> => x !== null);
        const bySym = new Map(candidates.map((c) => [c.ticker, c]));
        for (const sym of preferredOrder) {
          const hit = bySym.get(sym);
          if (hit) targets.push(hit);
        }
        for (const c of candidates) {
          if (targets.length >= 8) break;
          if (!targets.some((t) => t.address === c.address)) targets.push(c);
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
      const h24Raw = Number(attrs?.price_change_percentage?.h24);
      const h24 = Number.isFinite(h24Raw) && h24Raw !== 0 ? h24Raw : stock.fallbackH24;
      const baseSym = ticker.replace(/x$/i, '').toUpperCase();
      const candidateRef = rwaBySymbol.get(baseSym) ?? rwaBySymbol.get(ticker.toUpperCase()) ?? null;
      const externalRef =
        candidateRef && Number.isFinite(solanaPrice) && Math.abs(candidateRef - solanaPrice) / solanaPrice > 0.0001
          ? candidateRef
          : null;
      const refPrice = externalRef ?? (Number.isFinite(solanaPrice) && solanaPrice > 0 && 100 + h24 > 0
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
  @Get('rive-v1/:id')
  async getDynamicFrame(@Param('id') id: string, @Query() query: DynamicQuery, @Headers('x-plotrelay-build') build?: string,
    @Headers('authorization') header?: string) {
    await this.pass.assertFrame(header,id);
    return dynamicFrame(id, { mints: query.mints?.split(','), wallet: query.wallet, mint: query.mint, pool: query.pool, tokenPulse: this.tokenPulse, newsFlash: this.newsFlash, sources: this.sources }, Number(build ?? 0));
  }
  @Get('news-flash')
  getNewsFlash(@Query() query: NewsFlashQuery) {
    return this.newsFlash.getFlash({
      coinId: query.coin_id,
      wallet: query.wallet,
      mint: query.mint,
    });
  }
  @Get('launchyard')
  getLaunchyard() {
    return this.shedGecko.getLaunchyard();
  }
  @Get('departure-board')
  getDepartureBoard() {
    return this.shedGecko.getDepartureBoard();
  }
  @Get('rwa-vault')
  getRwaVault(@Query() query: RwaVaultQuery) {
    return this.rwaVault.inspect({ symbol: query.symbol, mint: query.mint });
  }
  @Get('sector-race')
  getSectorRace() {
    return this.sectorRace.getRace();
  }
  @Get('jupiter/quote')
  @Header('Cache-Control', 'private, no-store')
  async jupiterQuote(@Query() query: JupiterQuoteQuery, @Headers('x-plotrelay-quote') mode?: string) {
    const usdcMint = 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v';
    const data = await this.jupiter.quote({
      inputMint: query.inputMint ?? usdcMint,
      outputMint: query.outputMint,
      amount: query.amount,
      slippageBps: query.slippageBps ? Number(query.slippageBps) : undefined,
    }, mode);
    const seconds = Number(process.env.SWAP_REFRESH_SECONDS);
    return { ...data, refreshSeconds: Number.isInteger(seconds) && seconds >= 30 && seconds <= 300 ? seconds : 30 };
  }
  @Post('jupiter/swap')
  jupiterSwap(@Body() body: JupiterSwapBody) {
    return this.jupiter.swap({
      quoteResponse: body.quoteResponse,
      userPublicKey: body.userPublicKey,
    });
  }
}
@Module({ imports: [AuthModule, PassModule], controllers: [MarketController], providers: [CoinGeckoClient, SolanaRpcClient, WalletSources, WalletOrderFlow, WhaleLake, TokenPulse, HotPoolsService, NewsFlashService, ShedGeckoService, RwaVaultService, SectorRaceService, JupiterService], exports: [CoinGeckoClient, WalletSources, TokenPulse, NewsFlashService] })
export class MarketModule { }
