import { BadRequestException, Injectable, Logger, Optional } from '@nestjs/common';
import { canonicalWallet } from '../auth/signatures';
import { CoinGeckoClient } from '../market/coingecko.client';
import { RwaVaultService } from '../market/rwa-vault.service';
import { WalletSources } from '../market/wallet-sources.service';
import { MOSAIC_MODES } from '../panel.dto';
import { dynamicAiCatalog } from '../visualizations/dynamic-rives';
import { VISUALIZATIONS_SEED, type VisualizationSeed, type WalletTaxonomy } from '../visualizations/visualizations.seed';
import { VisualizationsService } from '../visualizations/visualizations.service';

const DEFAULT_SOL_POOL = '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2';
const WSOL_MINT = 'So11111111111111111111111111111111111111112';
const DIP = 'dyn-buy-the-dip-v1';
const WHAT_IF = 'dyn-what-if-v1';
const DISCOVERY_GROUPS = [
  ['dyn-whale-harbor-v1'], ['dyn-market-bakery-v1'],
  ['buy-radar-sonar-v1'], [DIP], ['sector-race-v1'],
  ['hot-pools-marquee-v1', 'hot-pools-grill-v1', 'hot-pools-poker-v1'],
  ['launchyard-v1', 'departure-board-v1'],
];
const SCAN_IDS = new Set(DISCOVERY_GROUPS.flat());
const SOLANA_RE = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;
const STABLES = new Set(['USDC', 'USDT', 'PYUSD', 'USDS', 'USDG', 'DAI', 'FDUSD', 'UXD']);
const MAJORS = new Set(['SOL', 'WSOL', 'WBTC', 'WETH', 'JUP', 'JITOSOL', 'MSOL', 'BSOL', 'PYTH', 'JTO', 'RAY']);

type WalletTokenSummary = {
  symbol: string;
  mint: string;
  valueUsd: number;
  weightPct: number;
  h24: number;
  pnl24hUsd: number;
  pool: string;
  group: 'STABLE' | 'XSTOCK' | 'MAJOR' | 'MEME';
  gtScore: number | null;
  top10Pct: number | null;
  liquidityUsd: number | null;
  liquidityHealth: number | null;
  isBroken: boolean;
};

type WalletAnalysis = {
  compositionPct: { stables: number; xstocks: number; memes: number; majors: number };
  netPnl24hUsd: number;
  topGainer: { symbol: string; mint: string; h24: number; pnl24hUsd: number } | null;
  topLoser: { symbol: string; mint: string; h24: number; pnl24hUsd: number } | null;
  riskTokens: { symbol: string; mint: string; reasons: string[]; gtScore: number | null; top10Pct: number | null }[];
  signals: string[];
  focusToken: WalletTokenSummary | null;
};

function classifyToken(symbol: string): WalletTokenSummary['group'] {
  const s = symbol.toUpperCase();
  if (STABLES.has(s)) return 'STABLE';
  if (s.endsWith('X') && s.length >= 4 && s !== 'UXD') return 'XSTOCK';
  if (MAJORS.has(s)) return 'MAJOR';
  return 'MEME';
}

function classifyWallet(tokens: WalletTokenSummary[], totalUsd: number): WalletTaxonomy {
  if (tokens.length === 0 || totalUsd < 5) return 'empty_wallet';
  const pct = (g: WalletTokenSummary['group']) =>
    tokens.filter((t) => t.group === g).reduce((sum, t) => sum + t.weightPct, 0);
  const xstockPct = pct('XSTOCK');
  const stablePct = pct('STABLE');
  const memePct = pct('MEME');
  if (xstockPct >= 35) return 'xstocks_trader';
  if (xstockPct + stablePct >= 65 && memePct < 15) return 'stocks_and_stables';
  if (memePct >= 35) return 'memecoin_whale';
  return 'mixed_portfolio';
}

export const MOSAIC_PRESETS = ['auto', 'pnl', 'staking', 'news', 'scenarios', 'dip', 'what_if'] as const;
export type MosaicPreset = (typeof MOSAIC_PRESETS)[number];

const FIXED_PRESETS = {
  staking: { id: 'prism-yield-v1', es: 'Staking de SOL', en: 'SOL staking' },
  news: { id: 'news-flash-v1', es: 'Noticias del mercado', en: 'Market news' },
} as const;

@Injectable()
export class AiMosaicService {
  private readonly logger = new Logger(AiMosaicService.name);
  private readonly recentByWallet = new Map<string, { ids: string[]; expiresAt: number }>();

  constructor(
    private readonly client: CoinGeckoClient,
    private readonly sources: WalletSources,
    private readonly visualizationsService: VisualizationsService,
    @Optional() private readonly rwaVault?: RwaVaultService,
  ) {}

  private buildAnalysis(tokens: WalletTokenSummary[], totalUsd: number): WalletAnalysis {
    const pct = (g: WalletTokenSummary['group']) =>
      Number(tokens.filter((t) => t.group === g).reduce((sum, t) => sum + t.weightPct, 0).toFixed(1));
    const compositionPct = {
      stables: pct('STABLE'),
      xstocks: pct('XSTOCK'),
      memes: pct('MEME'),
      majors: pct('MAJOR'),
    };
    const netPnl24hUsd = Number(tokens.reduce((sum, t) => sum + t.pnl24hUsd, 0).toFixed(2));
    const nonStables = tokens.filter((t) => t.group !== 'STABLE');
    const byGain = [...nonStables].sort((a, b) => b.h24 - a.h24);
    const best = byGain[0] ?? null;
    const worst = byGain[byGain.length - 1] ?? null;

    const riskTokens = tokens
      .map((t) => {
        const reasons: string[] = [];
        if (t.isBroken) reasons.push('contract_flagged');
        if (t.gtScore !== null && t.gtScore < 55) reasons.push(`low_gt_${t.gtScore}`);
        if (t.top10Pct !== null && t.top10Pct >= 40) reasons.push(`top10_${t.top10Pct}pct`);
        if ((t.liquidityHealth !== null && t.liquidityHealth < 40) || (t.liquidityUsd !== null && t.liquidityUsd > 0 && t.valueUsd > t.liquidityUsd * 0.15)) {
          reasons.push('thin_exit_liquidity');
        }
        return { symbol: t.symbol, mint: t.mint, reasons, gtScore: t.gtScore, top10Pct: t.top10Pct };
      })
      .filter((r) => r.reasons.length > 0);

    const signals: string[] = [];
    if (riskTokens.some((r) => r.reasons.includes('thin_exit_liquidity'))) signals.push('thin_exit_liquidity');
    if (riskTokens.some((r) => r.reasons.some((x) => x.startsWith('top10_')))) signals.push('whale_concentration');
    if (riskTokens.some((r) => r.reasons.includes('contract_flagged') || r.reasons.some((x) => x.startsWith('low_gt_')))) {
      signals.push('contract_security_alert');
    }
    if (netPnl24hUsd < -50 || (worst && worst.h24 <= -8)) signals.push('heavy_24h_drawdown');
    if (netPnl24hUsd > 50 || (best && best.h24 >= 8)) signals.push('strong_24h_rally');
    if (compositionPct.stables >= 15) signals.push('stable_reserve_active');
    else if (totalUsd > 20 && compositionPct.stables < 5) signals.push('low_stable_reserve');
    if (compositionPct.xstocks >= 25) signals.push('xstocks_dominant');
    if (compositionPct.memes >= 35) signals.push('memecoin_heavy');

    const firstRiskMint = riskTokens[0]?.mint;
    const focusToken =
      (firstRiskMint ? tokens.find((t) => t.mint === firstRiskMint) : undefined) ??
      [...nonStables].sort((a, b) => Math.abs(b.pnl24hUsd) - Math.abs(a.pnl24hUsd))[0] ??
      tokens[0] ??
      null;

    return {
      compositionPct,
      netPnl24hUsd,
      topGainer: best ? { symbol: best.symbol, mint: best.mint, h24: best.h24, pnl24hUsd: best.pnl24hUsd } : null,
      topLoser: worst && worst.h24 < 0 ? { symbol: worst.symbol, mint: worst.mint, h24: worst.h24, pnl24hUsd: worst.pnl24hUsd } : null,
      riskTokens: riskTokens.slice(0, 4),
      signals,
      focusToken,
    };
  }

  private async loadWalletContext(wallet?: string): Promise<{
    address?: string;
    walletType: WalletTaxonomy;
    totalUsd: number;
    tokens: WalletTokenSummary[];
    analysis: WalletAnalysis;
  }> {
    if (!wallet || !SOLANA_RE.test(wallet.trim())) {
      return {
        walletType: 'empty_wallet',
        totalUsd: 0,
        tokens: [],
        analysis: this.buildAnalysis([], 0),
      };
    }
    const address = canonicalWallet(wallet.trim());
    const rich = await this.sources.richInsights(address).catch(() => null);
    const items = Array.isArray(rich?.items) ? rich.items.slice(0, 10) : [];

    if (items.length === 0) {
      return {
        address,
        walletType: 'empty_wallet',
        totalUsd: 0,
        tokens: [],
        analysis: this.buildAnalysis([], 0),
      };
    }

    const totalUsd = Number(rich?.totalUsd ?? items.reduce((sum, t) => sum + Number(t.valueUsd ?? 0), 0));
    const multi = await this.client
      .get(`networks/solana/tokens/multi/${items.map((t) => t.mint).join(',')}`, { include: 'top_pools' })
      .catch(() => null);
    const poolByMint = new Map<string, string>();
    for (const item of multi?.data ?? []) {
      const addr = item?.attributes?.address;
      const poolId = item?.relationships?.top_pools?.data?.[0]?.id;
      if (typeof addr === 'string' && typeof poolId === 'string') {
        const poolAddr = poolId.replace(/^solana_/, '');
        if (SOLANA_RE.test(poolAddr)) poolByMint.set(addr, poolAddr);
      }
    }

    const tokens: WalletTokenSummary[] = items.map((t) => {
      const valueUsd = Number(t.valueUsd ?? 0);
      const h24 = Number(t.h24 ?? 0);
      const pnl24hUsd = h24 > -100 ? (valueUsd * h24) / (100 + h24) : 0;
      const group =
        t.category === 'RWA'
          ? 'XSTOCK'
          : t.category === 'STABLE'
            ? 'STABLE'
            : t.category === 'MAJOR'
              ? 'MAJOR'
              : classifyToken(t.symbol);
      return {
        symbol: t.symbol,
        mint: t.mint,
        valueUsd: Number(valueUsd.toFixed(2)),
        weightPct: Number(t.weightPct ?? ((100 * valueUsd) / Math.max(1, totalUsd)).toFixed(1)),
        h24: Number(h24.toFixed(2)),
        pnl24hUsd: Number(pnl24hUsd.toFixed(2)),
        pool: poolByMint.get(t.mint) ?? DEFAULT_SOL_POOL,
        group,
        gtScore: typeof t.gtScore === 'number' ? t.gtScore : null,
        top10Pct: typeof t.top10Pct === 'number' ? t.top10Pct : null,
        liquidityUsd: typeof t.liquidityUsd === 'number' ? t.liquidityUsd : null,
        liquidityHealth: typeof t.liquidityHealth === 'number' ? t.liquidityHealth : null,
        isBroken: Boolean(t.isBroken),
      };
    });

    return {
      address,
      walletType: classifyWallet(tokens, totalUsd),
      totalUsd: Number(totalUsd.toFixed(2)),
      tokens,
      analysis: this.buildAnalysis(tokens, totalUsd),
    };
  }

  private async askDeepSeek(params: {
    language: 'es' | 'en';
    wallet: Awaited<ReturnType<AiMosaicService['loadWalletContext']>>;
    catalog: VisualizationSeed[];
    avoidRepeatingIds: string[];
    scenarios?: boolean;
  }): Promise<any | null> {
    const apiKey = process.env.DEEPSEEK_API_KEY?.trim();
    if (!apiKey) return null;

    const compactCatalog = params.catalog.map((v) => ({
      id: v.id,
      category: v.category,
      scope: v.scope,
      supportedSizes: v.supportedSizes,
      recommendedSize: v.recommendedSize,
      maxSlots: v.maxSlots,
      purpose: v.purpose,
    }));

    const heroPool = [
      'pnl-neighborhood-days-v1',
      'pnl-marina-days-v1',
      'pnl-banquet-v1',
      'pnl-ranch-v1',
      'pnl-sushi-belt-v1',
      'portfolio-arrivals-v1',
      'contract-passport-board-v1',
    ];
    const suggestedHero = heroPool[Math.floor(Math.random() * heroPool.length)];

    const scanning = params.wallet.walletType === 'empty_wallet';
    const systemPrompt = params.scenarios ? [
      'Select the most relevant available historical scenario for the user. Use only the provided catalog.',
      'For market discovery use dyn-buy-the-dip-v1 with no mint. For historical simulation use dyn-what-if-v1 and an exact mint from topTokens or SOL.',
      'Never forecast prices, recommend a purchase or invent a return. Output JSON {"visualization":"id","tokenMint":"optional mint"}.',
    ].join(' ') : scanning ? [
      'Build a Solana discovery mosaic. Never imply the user owns any assets.',
      'Return JSON {"blocks":[{"mode":"grid","cells":[{"visualization":"id"}]}]}.',
      'Choose two or three automatic market views from the catalog with distinct signals: buying pressure, large individual buys, rising hourly volume, active pools, launches, sectors or drawdowns.',
      'Never select a specific mint or predict returns. No duplicate signals.',
      'Prefer options outside avoidRepeatingIds. No wallet or P&L widgets.',
    ].join(' ') : [
      'You are PlotRelay AI, a Solana dashboard mosaic architect.',
      'Return ONLY valid JSON with shape: {"title":string,"summary":string,"blocks":[{"id":"b1","mode":"grid","cells":[{"id":string,"span":1,"placement":{"x":0..3,"y":0..3,"width":1..4,"height":1..4},"split":"none","visualization":string,"tokenSymbol"?:string,"tokenMint"?:string,"pool"?:string}]}]}.',
      'Rules:',
      'Use dyn-buy-the-dip-v1 for discovery without a mint or dyn-what-if-v1 for hypothetical history when available. Neither predicts future performance.',
      '1. Use ONLY visualization ids present in catalog.',
      '2. Use ONE block with mode="grid" on a 4-column x 4-row grid (x: 0..3, y: 0..3, total 16 squares). Fill ALL 16 squares using 4 to 6 widgets (for example: one 4x2 hero + one 2x2 + two 2x1, or one 4x2 + two 2x1 + one 4x1) with ZERO overlaps and x+width<=4, y+height<=4.',
      '3. For each cell, "${width}x${height}" MUST be in that widget\'s supportedSizes (e.g. 4x2, 2x2, 4x1, 2x1, 1x1).',
      '4. Maximum 1 widget per category across the entire dashboard.',
      '5. MANDATORY: Include AT LEAST 1 widget with scope="single_token" (e.g. token-pet-v1, contract-printer-v1, contract-breaker-v1, token-pulse-reactor-v1, token-sentiment-stage-v1, crowd-hype-v1) bound to wallet.analysis.focusToken or a token from riskTokens/topLoser/topGainer (or SOL if empty).',
      `6. Analyze wallet.analysis.signals and pick widgets that directly answer what is happening in THIS wallet:
- whale_concentration -> whale-bridge-v1 or contract-passport-board-v1
- thin_exit_liquidity -> depth-cockpit-panel-v1 or liquidity-garden-v1
- contract_security_alert -> contract-printer-v1 or contract-breaker-v1 on the flagged token
- stable_reserve_active -> peg-parity-v1
- xstocks_dominant -> rwa-ticker-relay-v1, rwa-vu-console-v1, or rwa-gecko-vault-v1
- heavy_24h_drawdown or strong_24h_rally -> pnl-neighborhood-days-v1, pnl-marina-days-v1, pnl-banquet-v1, pnl-ranch-v1, or pnl-sushi-belt-v1
Feature "${suggestedHero}" as a 4x2 or 2x2 centerpiece when relevant.`,
      '7. Avoid repeating widgets listed in avoidRepeatingIds unless no alternative exists in that category.',
      '8. Honor the requested theme when supported by the catalog.',
      `9. Write title (<=50 chars) and summary (<=120 chars) in ${params.language === 'es' ? 'Spanish' : 'English'} citing concrete findings from THIS wallet (symbols, % weight, risk or 24h PnL).`,
    ].join('\n');

    const userMessage = JSON.stringify({
      userPrompt: params.scenarios ? 'Choose one historical scenario' : scanning ? 'Discover active Solana markets' : 'Analyze my wallet holdings, risks, liquidity and 24h PnL and build the best 4x4 mosaic',
      avoidRepeatingIds: params.avoidRepeatingIds,
      wallet: scanning && !params.scenarios ? { walletType: 'empty_wallet' } : {
        address: params.wallet.address ?? null,
        walletType: params.wallet.walletType,
        totalUsd: params.wallet.totalUsd,
        analysis: params.wallet.analysis,
        topTokens: params.wallet.tokens.slice(0, 8),
      },
      catalog: compactCatalog,
    });

    try {
      const res = await fetch('https://api.deepseek.com/chat/completions', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${apiKey}`,
        },
        body: JSON.stringify({
          model: 'deepseek-chat',
          temperature: 0.75,
          max_tokens: 1800,
          response_format: { type: 'json_object' },
          messages: [
            { role: 'system', content: systemPrompt },
            { role: 'user', content: userMessage },
          ],
        }),
        signal: AbortSignal.timeout(25_000),
      });
      if (!res.ok) {
        this.logger.warn(`DeepSeek HTTP ${res.status}`);
        return null;
      }
      const data = (await res.json()) as { choices?: { message?: { content?: string } }[] };
      const content = data.choices?.[0]?.message?.content;
      if (!content) return null;
      return JSON.parse(content);
    } catch (err) {
      this.logger.warn(`DeepSeek call failed: ${err instanceof Error ? err.message : String(err)}`);
      return null;
    }
  }

  private discoveryGrid(language: 'es' | 'en', available: Map<string, VisualizationSeed>,
                        suggestions: string[], recent: string[]) {
    const pool = [...available.keys()].filter(id => SCAN_IDS.has(id));
    if (!pool.length) throw new BadRequestException('No discovery views available');
    const offset = Math.floor(Math.random() * pool.length);
    const ranked = [...new Set([...suggestions.filter(id => pool.includes(id)),
      ...pool.slice(offset), ...pool.slice(0, offset)])];
    const chosen: string[] = [];
    const signals = new Set<number>();
    for (const id of [...ranked.filter(id => !recent.includes(id)), ...ranked]) {
      const signal = DISCOVERY_GROUPS.findIndex(group => group.includes(id));
      if (signals.has(signal)) continue;
      signals.add(signal);
      chosen.push(id);
    }
    const proposed = new Set(suggestions.filter(id => pool.includes(id))
      .map(id => DISCOVERY_GROUPS.findIndex(group => group.includes(id)))).size;
    const count = proposed >= 2 ? Math.min(3, proposed) : Math.random() < 0.5 ? 2 : 3;
    const ids = chosen.slice(0, count);
    if (ids.length === 1 && ranked.length > 1) ids.push(ranked.find(id => id !== ids[0])!);
    let y = 0;
    const cells = ids.map((visualization, i) => {
      const height = ids.length === 3 && i > 0 ? 1 : 2;
      const placement = { x: 0, y, width: 4, height };
      y += height;
      return { id: 'c' + (i + 1), visualization, placement };
    });
    return {
      title: language === 'es' ? 'Explora Solana' : 'Explore Solana',
      summary: language === 'es' ? 'Actividad del mercado en Solana.' : 'Solana market activity.',
      blocks: [{ id: 'b1', mode: 'grid', cells }],
    };
  }

  private buildFallbackRaw(
    wallet: Awaited<ReturnType<AiMosaicService['loadWalletContext']>>,
    language: 'es' | 'en',
  ) {
    const lead = wallet.tokens[0];
    if (wallet.walletType === 'xstocks_trader' || wallet.walletType === 'stocks_and_stables') {
      return {
        title: language === 'es' ? 'Panel RWA, Paridad y Contrato' : 'RWA, Parity & Contract Panel',
        summary: language === 'es' ? 'Emisores RWA, paridad stable, PnL y auditoría.' : 'RWA issuers, stable parity, PnL and audit.',
        blocks: [
          {
            id: 'b1',
            mode: 'grid',
            cells: [
              { id: 'c1', span: 1, placement: { x: 0, y: 0, width: 4, height: 2 }, visualization: 'rwa-ticker-relay-v1' },
              { id: 'c2', span: 1, placement: { x: 0, y: 2, width: 2, height: 1 }, visualization: 'peg-parity-v1' },
              { id: 'c3', span: 1, placement: { x: 2, y: 2, width: 2, height: 1 }, visualization: 'pnl-banquet-v1' },
              { id: 'c4', span: 1, placement: { x: 0, y: 3, width: 2, height: 1 }, visualization: 'portfolio-arrivals-v1' },
              { id: 'c5', span: 1, placement: { x: 2, y: 3, width: 2, height: 1 }, visualization: 'contract-printer-v1', tokenSymbol: lead?.symbol, tokenMint: lead?.mint, pool: lead?.pool },
            ],
          },
        ],
      };
    }
    return {
      title: language === 'es' ? 'Radar Degen, PnL y Token' : 'Degen PnL & Token Radar',
      summary: language === 'es' ? 'Contribución PnL, ballenas, pools y salud del token líder.' : 'PnL breakdown, whales, pools and lead token health.',
      blocks: [
        {
          id: 'b1',
          mode: 'grid',
          cells: [
            { id: 'c1', span: 1, placement: { x: 0, y: 0, width: 4, height: 2 }, visualization: 'pnl-sushi-belt-v1' },
            { id: 'c2', span: 1, placement: { x: 0, y: 2, width: 2, height: 1 }, visualization: 'whale-bridge-v1' },
            { id: 'c3', span: 1, placement: { x: 2, y: 2, width: 2, height: 1 }, visualization: 'token-pet-v1', tokenSymbol: lead?.symbol, tokenMint: lead?.mint, pool: lead?.pool },
            { id: 'c4', span: 1, placement: { x: 0, y: 3, width: 4, height: 1 }, visualization: 'hot-pools-poker-v1' },
          ],
        },
      ],
    };
  }

  private normalizeBlocks(
    rawBlocks: any[],
    wallet: Awaited<ReturnType<AiMosaicService['loadWalletContext']>>,
    catalogMap: Map<string, VisualizationSeed>,
    avoidRepeatingIds: string[] = [],
    rwaMints: Set<string> = new Set(),
  ) {
    const validModes = new Set<string>(MOSAIC_MODES);
    const usedCategories = new Set<string>();
    const scanning = wallet.walletType === 'empty_wallet';
    const holdings = scanning ? [] : wallet.tokens;
    const defaultToken = scanning ? { symbol: 'SOL', mint: WSOL_MINT, pool: DEFAULT_SOL_POOL } : wallet.tokens[0];
    const isSupportedRwa = (t: WalletTokenSummary) =>
      rwaMints.size > 0 ? rwaMints.has(t.mint) : t.group === 'XSTOCK';
    const blocks: any[] = [];
    const charts: any[] = [];

    const buildChart = (spec: VisualizationSeed, rawChart: any) => {
      const isRwaVault = spec.dataSource === 'market/rwa-vault';
      if (isRwaVault) {
        const rwaToken =
          holdings.find((t) => t.mint === rawChart?.tokenMint && isSupportedRwa(t)) ??
          holdings.find((t) =>
            rawChart?.tokenSymbol && t.symbol.toUpperCase() === String(rawChart.tokenSymbol).toUpperCase() && isSupportedRwa(t),
          ) ??
          holdings.find(isSupportedRwa);
        const chart: Record<string, any> = {
          visualization: spec.id,
          pool: rwaToken?.pool ?? DEFAULT_SOL_POOL,
          metric: 'base_token_price_usd',
          preset: 'lava-v1',
        };
        if (!scanning && rwaToken) {
          chart.tokenMint = rwaToken.mint;
          chart.tokenSymbol = rwaToken.symbol;
        }
        return chart;
      }
      const matchedToken = spec.id === WHAT_IF && rawChart?.tokenMint === WSOL_MINT
        ? { symbol: 'SOL', mint: WSOL_MINT, pool: DEFAULT_SOL_POOL }
        : holdings.find(t => t.mint === rawChart?.tokenMint) ?? holdings.find(
          (t) =>
            t.symbol.toUpperCase() === String(rawChart?.tokenSymbol ?? '').toUpperCase(),
        ) ?? defaultToken;
      const poolCandidate =
        typeof rawChart?.pool === 'string' && SOLANA_RE.test(rawChart.pool)
          ? rawChart.pool
          : matchedToken?.pool ?? DEFAULT_SOL_POOL;
      const chart: Record<string, any> = {
        visualization: spec.id,
        pool: poolCandidate,
        metric: 'base_token_price_usd',
        preset: 'lava-v1',
      };
      if (wallet.address && spec.scope === 'wallet') {
        chart.portfolioWallet = wallet.address;
      }
      if (!scanning && matchedToken && !(spec.scope === 'market_discovery' && spec.id.startsWith('dyn-'))) {
        chart.tokenMint = matchedToken.mint;
        chart.tokenSymbol = matchedToken.symbol;
      }
      if (spec.id === 'news-flash-v1' && wallet.address && !chart.portfolioWallet) {
        chart.portfolioWallet = wallet.address;
      }
      return chart;
    };

    const gridRawBlock = rawBlocks.find((rb) => rb?.mode === 'grid' && Array.isArray(rb?.cells));
    if (gridRawBlock) {
      const occupied = new Set<number>();
      const cells: any[] = [];
      const canPlace = (x: number, y: number, w: number, h: number) => {
        if (x < 0 || y < 0 || w < 1 || h < 1 || x + w > 4 || y + h > 4) return false;
        for (let yy = y; yy < y + h; yy++) {
          for (let xx = x; xx < x + w; xx++) {
            if (occupied.has(yy * 4 + xx)) return false;
          }
        }
        return true;
      };
      const mark = (x: number, y: number, w: number, h: number) => {
        for (let yy = y; yy < y + h; yy++) {
          for (let xx = x; xx < x + w; xx++) {
            occupied.add(yy * 4 + xx);
          }
        }
      };
      const findFit = (spec: VisualizationSeed, prefW?: number, prefH?: number) => {
        const candidates: [number, number][] = [];
        if (prefW && prefH && spec.supportedSizes.includes(`${prefW}x${prefH}` as any)) {
          candidates.push([prefW, prefH]);
        }
        for (const sz of [spec.recommendedSize, ...spec.supportedSizes]) {
          const [sw, sh] = sz.split('x').map(Number);
          if (sw && sh && !candidates.some(([cw, ch]) => cw === sw && ch === sh)) {
            candidates.push([sw, sh]);
          }
        }
        for (const [w, h] of candidates) {
          for (let y = 0; y <= 4 - h; y++) {
            for (let x = 0; x <= 4 - w; x++) {
              if (canPlace(x, y, w, h)) return { x, y, width: w, height: h };
            }
          }
        }
        return null;
      };

      for (let cIdx = 0; cIdx < Math.min(12, gridRawBlock.cells.length); cIdx++) {
        const rc = gridRawBlock.cells[cIdx];
        const rawChart = rc?.chart ?? rc;
        const vizId = typeof rawChart?.visualization === 'string' ? rawChart.visualization : '';
        const spec = catalogMap.get(vizId);
        // The curated scan grid has three different instruments in discovery.
        if (!spec || (!scanning && usedCategories.has(spec.category))) continue;
        const p = rc?.placement;
        const px = Number.isInteger(p?.x) ? p.x : -1;
        const py = Number.isInteger(p?.y) ? p.y : -1;
        const pw = Number.isInteger(p?.width) ? p.width : 0;
        const ph = Number.isInteger(p?.height) ? p.height : 0;
        const placement =
          px >= 0 && py >= 0 && spec.supportedSizes.includes(`${pw}x${ph}` as any) && canPlace(px, py, pw, ph)
            ? { x: px, y: py, width: pw, height: ph }
            : findFit(spec, pw || undefined, ph || undefined);
        if (!placement) continue;

        mark(placement.x, placement.y, placement.width, placement.height);
        usedCategories.add(spec.category);
        const chart = buildChart(spec, rawChart);
        charts.push(chart);
        cells.push({
          id: typeof rc?.id === 'string' && rc.id ? rc.id : `c_${cells.length + 1}`,
          span: 1,
          placement,
          split: 'none',
          chart,
        });
      }

      if (scanning) return { charts, blocks: cells.length ? [{ id: 'b1', mode: 'grid', cells }] : [] };

      const hasSingleToken = charts.some((c) => catalogMap.get(c.visualization)?.scope === 'single_token');
      if (!hasSingleToken) {
        if (occupied.size >= 16 && cells.length > 1) {
          const removed = cells.pop();
          charts.pop();
          if (removed?.placement) {
            const p = removed.placement;
            for (let yy = p.y; yy < p.y + p.height; yy++) {
              for (let xx = p.x; xx < p.x + p.width; xx++) occupied.delete(yy * 4 + xx);
            }
          }
        }
        const singleCandidates = wallet.analysis.signals.includes('contract_security_alert')
          ? ['contract-printer-v1', 'contract-breaker-v1', 'token-pet-v1', 'token-pulse-reactor-v1']
          : ['token-pet-v1', 'token-pulse-reactor-v1', 'contract-printer-v1', 'contract-breaker-v1'];
        const avoidSet = new Set(avoidRepeatingIds);
        const ordered = [
          ...singleCandidates.filter((id) => !avoidSet.has(id)),
          ...singleCandidates.filter((id) => avoidSet.has(id)),
        ];
        for (const sid of ordered) {
          const spec = catalogMap.get(sid);
          if (!spec || usedCategories.has(spec.category)) continue;
          const fit = findFit(spec);
          if (fit) {
            mark(fit.x, fit.y, fit.width, fit.height);
            usedCategories.add(spec.category);
            const targetToken = wallet.analysis.focusToken ?? defaultToken;
            const chart = buildChart(spec, targetToken ? { tokenSymbol: targetToken.symbol, tokenMint: targetToken.mint, pool: targetToken.pool } : {});
            charts.push(chart);
            cells.push({ id: `c_${cells.length + 1}`, span: 1, placement: fit, split: 'none', chart });
            break;
          }
        }
      }

      const signalPriority: string[] = [];
      if (wallet.analysis.signals.includes('whale_concentration')) signalPriority.push('whale-bridge-v1', 'contract-passport-board-v1');
      if (wallet.analysis.signals.includes('thin_exit_liquidity')) signalPriority.push('depth-cockpit-panel-v1', 'liquidity-garden-v1');
      if (wallet.analysis.signals.includes('xstocks_dominant') && holdings.some(isSupportedRwa)) {
        signalPriority.push('rwa-ticker-relay-v1', 'rwa-vu-console-v1');
      }
      if (wallet.analysis.signals.includes('stable_reserve_active')) signalPriority.push('peg-parity-v1');
      if (wallet.analysis.signals.includes('heavy_24h_drawdown') || wallet.analysis.signals.includes('strong_24h_rally')) {
        signalPriority.push('pnl-neighborhood-days-v1', 'pnl-marina-days-v1', 'pnl-banquet-v1');
      }

      const baseFillers = [
        'pnl-neighborhood-days-v1',
        'pnl-marina-days-v1',
        'pnl-banquet-v1',
        'pnl-ranch-v1',
        'pnl-sushi-belt-v1',
        'portfolio-arrivals-v1',
        'hot-pools-grill-v1',
        'hot-pools-poker-v1',
        'sector-race-v1',
        'contract-passport-board-v1',
        'whale-bridge-v1',
        'depth-cockpit-panel-v1',
        'gm-rekt-clock-v1',
      ];
      const fOff = Math.floor(Math.random() * baseFillers.length);
      const rotated = [...baseFillers.slice(fOff), ...baseFillers.slice(0, fOff)];
      const avoidSet = new Set(avoidRepeatingIds);
      const fillerCandidates = [...new Set([...signalPriority, ...rotated])];
      const prioritizedFillers = [
        ...fillerCandidates.filter((id) => !avoidSet.has(id)),
        ...fillerCandidates.filter((id) => avoidSet.has(id)),
      ];
      for (const fid of prioritizedFillers) {
        if (occupied.size >= 16 || cells.length >= 7) break;
        const spec = catalogMap.get(fid);
        if (!spec || usedCategories.has(spec.category)) continue;
        if (!wallet.address && spec.scope === 'wallet') continue;
        const fit = findFit(spec);
        if (!fit) continue;
        mark(fit.x, fit.y, fit.width, fit.height);
        usedCategories.add(spec.category);
        const chart = buildChart(spec, {});
        charts.push(chart);
        cells.push({ id: `c_${cells.length + 1}`, span: 1, placement: fit, split: 'none', chart });
      }

      if (cells.length > 0) {
        blocks.push({ id: 'b1', mode: 'grid', cells });
        return { charts, blocks };
      }
    }

    for (let bIdx = 0; bIdx < Math.min(4, rawBlocks.length); bIdx++) {
      const rb = rawBlocks[bIdx];
      const mode = validModes.has(rb?.mode) ? rb.mode : 'row2';
      const rawCells = Array.isArray(rb?.cells) ? rb.cells : [];
      const cells: any[] = [];

      for (let cIdx = 0; cIdx < Math.min(4, rawCells.length); cIdx++) {
        const rc = rawCells[cIdx];
        const rawChart = rc?.chart ?? rc;
        const vizId = typeof rawChart?.visualization === 'string' ? rawChart.visualization : '';
        const spec = catalogMap.get(vizId);
        if (!spec || usedCategories.has(spec.category)) continue;

        let span = rc?.span === 2 ? 2 : 1;
        if (mode === 'full1') span = 2;
        if (spec.id === 'launchyard-v1' && span !== 2) continue;
        if (mode === 'row2' && !spec.supportedSizes.includes('2x1')) {
          if (spec.supportedSizes.includes('4x2') || spec.supportedSizes.includes('4x1')) {
            // Promote wide/tall-only widgets (like wallet-protection-v1) out of cramped 2x1
            span = 2;
          } else continue;
        }

        usedCategories.add(spec.category);
        const chart = buildChart(spec, rawChart);
        charts.push(chart);
        cells.push({
          id: typeof rc?.id === 'string' && rc.id ? rc.id : `c${bIdx + 1}_${cIdx + 1}`,
          span,
          split: 'none',
          chart,
        });
      }

      if (cells.length > 0) {
        let finalMode = mode;
        if (cells.length === 1) finalMode = 'full1';
        else if (mode === 'row2' && cells.some((cell) => cell.span === 2)) finalMode = 'mosaic4';
        if (finalMode === 'full1') cells[0].span = 2;
        blocks.push({
          id: typeof rb?.id === 'string' && rb.id ? rb.id : `b${bIdx + 1}`,
          mode: finalMode,
          cells,
        });
      }
    }

    return { charts, blocks };
  }

  async generateMosaic(input: { locked?: Set<string>; build?: number; wallet?: string; preset?: MosaicPreset; periodDays?: number; language?: 'es' | 'en'; excludeIds?: string[] }) {
    const language = input.language === 'en' ? 'en' : 'es';
    const wallet = await this.loadWalletContext(input.preset === 'dip' ? undefined : input.wallet);

    if (input.preset === 'scenarios' || input.preset === 'dip' || input.preset === 'what_if') {
      const catalog = dynamicAiCatalog(input.build ?? 0).filter(v =>
        (v.id === DIP || v.id === WHAT_IF) && !input.locked?.has(v.id));
      const choice = input.preset === 'scenarios' && catalog.length > 1
        ? await this.askDeepSeek({wallet, language, catalog, scenarios:true, avoidRepeatingIds:[]}) : null;
      const requested = input.preset === 'dip' ? DIP : input.preset === 'what_if' ? WHAT_IF : choice?.visualization;
      const scene = catalog.find(v=>v.id === requested) ??
        (input.preset === 'scenarios' ? catalog.find(v=>v.id === (wallet.tokens.length ? WHAT_IF : DIP)) ?? catalog[0] : undefined);
      if (!scene) throw new BadRequestException('Scenario unavailable');
      const token = choice?.tokenMint === WSOL_MINT ? { mint: WSOL_MINT, symbol: 'SOL' }
        : wallet.tokens.find(t => t.mint === choice?.tokenMint) ?? wallet.analysis.focusToken ?? wallet.tokens[0];
      const chart = {
        visualization:scene.id, pool:DEFAULT_SOL_POOL, metric:'base_token_price_usd', preset:'lava-v1',
        ...(scene.id === WHAT_IF ? {tokenMint:token?.mint ?? WSOL_MINT, tokenSymbol:token?.symbol ?? 'SOL'} : {}),
      };
      const cell = {id:'scenario',span:1,split:'none',placement:{x:0,y:0,width:4,height:2},chart};
      return { title: language === 'es' ? scene.label : scene.labelEn, walletType:wallet.walletType,
        spec:{charts:[chart],blocks:[{id:'b1',mode:'grid',cells:[cell]}]} };
    }
    if (input.preset && input.preset !== 'auto') {
      const days = input.periodDays ?? 7;
      if (input.preset === 'pnl' && ![7,15].includes(days)) throw new BadRequestException('Unsupported P&L period');
      const preset = input.preset === 'pnl'
        ? { id: days === 15 ? 'pnl-marina-days-v1' : 'pnl-smoke-table-7d-v1', es:'P&L de '+days+' días', en:days+'-day P&L' }
        : FIXED_PRESETS[input.preset];
      if (input.locked?.has(preset.id)) throw new BadRequestException('Catalog pass required');
      const catalog = new Map(VISUALIZATIONS_SEED.filter(item => item.id === preset.id).map(item => [item.id, item]));
      const normalized = this.normalizeBlocks([{
        mode: 'grid',
        cells: [{
          visualization: preset.id,
          placement: { x: 0, y: 0, width: 4, height: 2 },
        }],
      }], wallet, catalog);
      return { title: preset[language], walletType: wallet.walletType, spec: normalized };
    }

    const cacheKey = wallet.address ?? 'empty';
    const cachedRecent = this.recentByWallet.get(cacheKey);
    const recentIds = cachedRecent && cachedRecent.expiresAt > Date.now() ? cachedRecent.ids : [];
    const avoidRepeatingIds = [...new Set([...(input.excludeIds ?? []).filter(id => VISUALIZATIONS_SEED.some(item => item.id === id)), ...recentIds])].slice(0, 10);

    const [walletCatalog, discoveryCatalog, singleTokenCatalog] = await Promise.all([
      this.visualizationsService.listContext({ walletType: wallet.walletType }),
      this.visualizationsService.listContext({ scope: 'market_discovery' }),
      this.visualizationsService.listContext({ scope: 'single_token' }),
    ]);

    // The model and automatic gap fillers must respect the same wallet constraints.
    // Seeker skins are applied on device. Token balances cannot attest a phone model.
    const dynamic = dynamicAiCatalog(input.build ?? 0);
    const eligible = [...VISUALIZATIONS_SEED, ...dynamic].filter(seed => !seed.id.startsWith('seeker-') && !input.locked?.has(seed.id)).filter(
      (seed) => wallet.walletType === 'empty_wallet'
        ? seed.aiSelectable && SCAN_IDS.has(seed.id)
        : seed.scope !== 'wallet' || Boolean(wallet.address),
    );
    const eligibleById = new Map(eligible.map((seed) => [seed.id, seed]));
    const mergedById = new Map<string, VisualizationSeed>();
    for (const item of [...walletCatalog, ...discoveryCatalog, ...singleTokenCatalog, ...dynamic]) {
      const seed = eligibleById.get(item.id);
      if (seed) mergedById.set(seed.id, seed);
    }
    const catalog = [...mergedById.values()];

    const aiResponse = await this.askDeepSeek({
      language,
      wallet,
      catalog,
      avoidRepeatingIds,
    });

    const proposals = Array.isArray(aiResponse?.blocks) ? aiResponse.blocks : [];
    const raw = wallet.walletType === 'empty_wallet'
      ? this.discoveryGrid(language, eligibleById, proposals.flatMap((block: any) =>
          Array.isArray(block?.cells) ? block.cells.map((cell: any) => (cell?.chart ?? cell)?.visualization).filter((id: string)=>eligibleById.has(id)) : []), avoidRepeatingIds)
      : proposals.length > 0
        ? aiResponse
        : this.buildFallbackRaw(wallet, language);

    const rwaMints = new Set<string>();
    if (this.rwaVault && wallet.walletType !== 'empty_wallet') {
      const rwaRes = await this.rwaVault.supportedAssets().catch(() => null);
      for (const row of rwaRes?.data ?? []) {
        const mint = row?.attributes?.address;
        if (typeof mint === 'string' && mint) rwaMints.add(mint);
      }
    }

    let normalized = this.normalizeBlocks(raw.blocks, wallet, eligibleById, avoidRepeatingIds, rwaMints);
    if (normalized.blocks.length === 0 && wallet.walletType !== 'empty_wallet') {
      const fb = this.buildFallbackRaw(wallet, language);
      normalized = this.normalizeBlocks(fb.blocks, wallet, eligibleById, avoidRepeatingIds, rwaMints);
    }

    const generatedIds = normalized.charts.map((c: any) => String(c.visualization)).filter(Boolean);
    this.recentByWallet.set(cacheKey, {
      ids: [...new Set([...generatedIds, ...recentIds])].slice(0, 8),
      expiresAt: Date.now() + 10 * 60_000,
    });

    return {
      title:
        typeof raw.title === 'string' && raw.title.trim()
          ? raw.title.trim().slice(0, 120)
          : language === 'es'
            ? 'Mosaico IA PlotRelay'
            : 'PlotRelay AI Mosaic',
      summary:
        typeof raw.summary === 'string' && raw.summary.trim()
          ? raw.summary.trim().slice(0, 240)
          : undefined,
      walletType: wallet.walletType,
      spec: {
        charts: normalized.charts,
        blocks: normalized.blocks,
      },
    };
  }
}
