import { PassModule, CatalogPass } from '../premium/pass';
import { dynamicFrame } from '../visualizations/dynamic-rives';
import { forWalletRive } from './rive-empty-wallet';
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { BadGatewayException, HttpException, Body, Controller, Get, Header, Headers, Module, Param, Post, Query, UseGuards } from '@nestjs/common';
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
class TokenPulseQuery {
  @IsOptional() @IsIn(['pet']) details?: string;
  @IsOptional() @IsIn(['5M', '1H', '24H']) timeframe?: PulseTimeframe; }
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
  @Get('tokens/:address/pulse') async pulse(@Param() token: Pool, @Query() query: TokenPulseQuery) {
    try {
      return await this.tokenPulse.forPoolOrToken(token.address, query.timeframe ?? '1H', query.details === 'pet');
    } catch (error) {
      if (error instanceof HttpException && error.getStatus() === 404) return { mint: token.address, noData: true };
      throw error;
    }
  }
  private selection(snapshot: Awaited<ReturnType<WalletSources['richInsights']>>) {
    if (!snapshot.items.length) return snapshot;
    const items = snapshot.items.map(item => item.hasPosition ? item
      : { ...item, valueUsd: null, weightPct: null });
    return { ...snapshot, items, totalUsd: items.every(item => item.hasPosition)
      ? snapshot.totalUsd : null };
  }
  @Get('tokens/rich') async richTokens(@Query() query: MintsQuery) {
    const mints = query.mints ? query.mints.split(',') : [];
    return this.selection(await this.sources.richInsights(undefined, mints));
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
    const q = query.q.trim();
    const exact = new RegExp('^' + poolPattern + '$').test(q);
    const response = await this.client.get('search/pools', {
      network: 'solana', query: q, include: 'base_token,quote_token',
    }).catch(error => {
      if (!exact) throw error;
      return null;
    });
    if (!exact) return this.attachPoolImages(response);
    const matches = (response?.data ?? []).filter((row: any) =>
      row.attributes?.address === q || row.relationships?.base_token?.data?.id === 'solana_' + q);
    if (matches.length) return this.attachPoolImages({ ...response, data: matches });
    // An exact mint may only be a quote token or have no searchable pool.
    const token = await this.client.get('networks/solana/tokens/' + q, { include: 'top_pools' }).catch(() => null);
    const attrs = token?.data?.attributes;
    if (attrs?.address !== q && token?.data?.id !== 'solana_' + q) return { data: [] };
    return { data: [{
      id: 'solana_' + q, type: 'token',
      attributes: { address: q, name: attrs?.symbol || attrs?.name || q.slice(0, 8),
        image_url: attrs?.image_url, base_token_price_usd: attrs?.price_usd },
      relationships: { base_token: { data: { id: 'solana_' + q } } },
    }] };
  }
  @Get('tokens/:address/balance')
  async balance(@Param() token: Pool) {
    try {
      const pulse = await this.tokenPulse.forToken(token.address, '24H');
      return { transactions: { h24: pulse.transactions24h } };
    } catch (error) {
      if (error instanceof HttpException && error.getStatus() === 404) return { noData: true };
      throw error;
    }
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
    if (!Array.isArray(result?.data?.attributes?.balances)) throw new BadGatewayException('Wallet balances unavailable');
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
  @Get('tokens/cart') cart(@Query() query: MintsQuery) {
    return this.tokenPulse.cartPrices(query.mints?.split(',') ?? []);
  }
  @Get('tokens/order-flow') selectedFlow(@Query() query: MintsQuery) {
    return this.orderFlow.forMints(query.mints?.split(',') ?? []);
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
    if (mints) return this.selection(snapshot);
    return query.period ? snapshot : forWalletRive(snapshot);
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
    let targets: { ticker: string; address: string; fallbackImage: string | null }[] = [];
    if (query.addresses) {
      targets = query.addresses.split(',').map((address) => ({
        ticker: address.slice(0, 6),
        address,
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
      const price = Number(attrs?.price_usd);
      const solanaPrice = Number.isFinite(price) && price > 0 ? price : null;
      const baseSym = ticker.replace(/x$/i, '').toUpperCase();
      const refPrice = rwaBySymbol.get(baseSym) ?? null;
      const spreadPct = solanaPrice !== null && refPrice !== null
        ? Number((((solanaPrice - refPrice) / refPrice) * 100).toFixed(2)) : null;
      return {
        ticker,
        address: stock.address,
        priceUsd: solanaPrice,
        referencePriceUsd: refPrice,
        spreadPct,
        referenceSource: refPrice === null ? null : "CoinGecko RWA",
        isPremium: spreadPct === null ? null : spreadPct > 0,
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
    return dynamicFrame(id, { client: this.client, mints: query.mints?.split(','), wallet: query.wallet, mint: query.mint, pool: query.pool, tokenPulse: this.tokenPulse, newsFlash: this.newsFlash, sources: this.sources }, Number(build ?? 0));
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
  @Get('rwa-assets') supportedStocks() {
    return this.rwaVault.supportedAssets();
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
@Module({ imports: [AuthModule, PassModule], controllers: [MarketController], providers: [CoinGeckoClient, SolanaRpcClient, WalletSources, WalletOrderFlow, WhaleLake, TokenPulse, HotPoolsService, NewsFlashService, ShedGeckoService, RwaVaultService, SectorRaceService, JupiterService], exports: [CoinGeckoClient, WalletSources, TokenPulse, NewsFlashService, RwaVaultService] })
export class MarketModule { }
