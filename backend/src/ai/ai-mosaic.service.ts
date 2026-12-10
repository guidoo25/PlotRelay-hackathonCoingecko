import { Injectable, Logger } from '@nestjs/common';
import { canonicalWallet } from '../auth/signatures';
import { CoinGeckoClient } from '../market/coingecko.client';
import { MOSAIC_MODES } from '../panel.dto';
import { VISUALIZATIONS_SEED, type VisualizationSeed, type WalletTaxonomy } from '../visualizations/visualizations.seed';
import { VisualizationsService } from '../visualizations/visualizations.service';

const DEFAULT_SOL_POOL = '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2';
const WSOL_MINT = 'So11111111111111111111111111111111111111112';
const SOLANA_RE = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;
const STABLES = new Set(['USDC', 'USDT', 'PYUSD', 'USDS', 'USDG', 'DAI', 'FDUSD', 'UXD']);
const MAJORS = new Set(['SOL', 'WSOL', 'WBTC', 'WETH', 'JUP', 'JITOSOL', 'MSOL', 'BSOL', 'PYTH', 'JTO', 'RAY']);

type WalletTokenSummary = {
  symbol: string;
  mint: string;
  valueUsd: number;
  weightPct: number;
  h24: number;
  pool: string;
  group: 'STABLE' | 'XSTOCK' | 'MAJOR' | 'MEME';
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

@Injectable()
export class AiMosaicService {
  private readonly logger = new Logger(AiMosaicService.name);

  constructor(
    private readonly client: CoinGeckoClient,
    private readonly visualizationsService: VisualizationsService,
  ) {}

  private async loadWalletContext(wallet?: string): Promise<{
    address?: string;
    walletType: WalletTaxonomy;
    totalUsd: number;
    tokens: WalletTokenSummary[];
  }> {
    if (!wallet || !SOLANA_RE.test(wallet.trim())) {
      return { walletType: 'empty_wallet', totalUsd: 0, tokens: [] };
    }
    const address = canonicalWallet(wallet.trim());
    const balancesRes = await this.client
      .get(`wallets/${address}/balances`, { networks: 'solana' })
      .catch(() => null);
    const raw: { address?: string; symbol?: string; token_type?: string; value_usd?: unknown; price_change_percentage?: { h24?: unknown } }[] =
      balancesRes?.data?.attributes?.balances ?? [];

    const parsed = raw
      .map((item) => {
        const mint = item.token_type === 'native' ? WSOL_MINT : (item.address ?? '');
        const symbol = (item.symbol ?? '').trim() || mint.slice(0, 5);
        const valueUsd = Number(item.value_usd ?? 0);
        const h24 = Number(item.price_change_percentage?.h24 ?? 0);
        return {
          mint,
          symbol,
          valueUsd: Number.isFinite(valueUsd) && valueUsd > 0 ? valueUsd : 0,
          h24: Number.isFinite(h24) ? h24 : 0,
          group: classifyToken(symbol),
        };
      })
      .filter((t) => SOLANA_RE.test(t.mint) && t.valueUsd >= 0.5)
      .sort((a, b) => b.valueUsd - a.valueUsd)
      .slice(0, 8);

    const totalUsd = parsed.reduce((sum, t) => sum + t.valueUsd, 0);
    if (parsed.length === 0) {
      return { address, walletType: 'empty_wallet', totalUsd: 0, tokens: [] };
    }

    const multi = await this.client
      .get(`networks/solana/tokens/multi/${parsed.map((t) => t.mint).join(',')}`, { include: 'top_pools' })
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

    const tokens: WalletTokenSummary[] = parsed.map((t) => ({
      symbol: t.symbol,
      mint: t.mint,
      valueUsd: Number(t.valueUsd.toFixed(2)),
      weightPct: Number(((100 * t.valueUsd) / Math.max(1, totalUsd)).toFixed(1)),
      h24: Number(t.h24.toFixed(2)),
      pool: poolByMint.get(t.mint) ?? DEFAULT_SOL_POOL,
      group: t.group,
    }));

    return {
      address,
      walletType: classifyWallet(tokens, totalUsd),
      totalUsd: Number(totalUsd.toFixed(2)),
      tokens,
    };
  }

  private async askDeepSeek(params: {
    prompt?: string;
    language: 'es' | 'en';
    wallet: Awaited<ReturnType<AiMosaicService['loadWalletContext']>>;
    catalog: VisualizationSeed[];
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

    const systemPrompt = [
      'You are PlotRelay AI, a Solana dashboard mosaic architect.',
      'Return ONLY valid JSON with shape: {"title":string,"summary":string,"blocks":[{ "id":string,"mode":"full1"|"row2"|"bentoLeft3"|"mosaic4","cells":[{"id":string,"span":1|2,"visualization":string,"tokenSymbol"?:string,"tokenMint"?:string,"pool"?:string}] }]}.',
      'Rules:',
      '1. Use ONLY visualization ids present in catalog.',
      '2. Pick 2 to 3 blocks (3 to 6 widgets total) forming a clean mobile mosaic.',
      '3. Maximum 1 widget per category across the entire dashboard.',
      '4. Respect supportedSizes: full1 is 4x1; row2 has two 2x1 cells; bentoLeft3 has a 2x2 cell first and two 2x1 cells. In mosaic4, span=2 uses a full row. Use full1 for Hot Pools Marquee, and prefer the first bentoLeft3 cell for Asset Orbit or use full1. Never place launchyard-v1 in span=1.',
      '5. If walletType is empty_wallet, prioritize scope="market_discovery" widgets (launchyard-v1, departure-board-v1, hot-pools-marquee-v1, rwa-spread-v1).',
      '6. For memecoin_whale include risk/order-flow/depth/discovery (e.g. whale-bridge-v1, depth-cockpit-panel-v1, gm-rekt-clock-v1, trade-harvest-v1, token-pulse-reactor-v1).',
      '7. For xstocks_trader or stocks_and_stables include RWA/parity (e.g. rwa-gecko-vault-v1, rwa-spread-v1, peg-parity-v1, pnl-segmented-ring-v1).',
      '8. For single_token widgets, pick tokenSymbol/tokenMint/pool from the user wallet tokens when available.',
      `9. Write title (<=50 chars) and summary (<=120 chars) in ${params.language === 'es' ? 'Spanish' : 'English'}.`,
    ].join('\n');

    const userMessage = JSON.stringify({
      userPrompt: params.prompt?.trim() || 'Build the best mosaic dashboard for my current wallet',
      wallet: {
        address: params.wallet.address ?? null,
        walletType: params.wallet.walletType,
        totalUsd: params.wallet.totalUsd,
        topTokens: params.wallet.tokens.slice(0, 6),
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
          temperature: 0.35,
          max_tokens: 1400,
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

  private buildFallbackRaw(
    wallet: Awaited<ReturnType<AiMosaicService['loadWalletContext']>>,
    language: 'es' | 'en',
  ) {
    const lead = wallet.tokens[0];
    if (wallet.walletType === 'empty_wallet') {
      return {
        title: language === 'es' ? 'Radar de Mercado Solana' : 'Solana Market Radar',
        summary: language === 'es' ? 'Supervivencia de lanzamientos, pools calientes y RWA.' : 'Launch survival, hot pools and RWA spread.',
        blocks: [
          { id: 'b1', mode: 'full1', cells: [{ id: 'c1', span: 2, visualization: 'launchyard-v1' }] },
          {
            id: 'b2',
            mode: 'row2',
            cells: [
              { id: 'c2', span: 1, visualization: 'hot-pools-marquee-v1' },
              { id: 'c3', span: 1, visualization: 'rwa-spread-v1' },
            ],
          },
        ],
      };
    }
    if (wallet.walletType === 'xstocks_trader' || wallet.walletType === 'stocks_and_stables') {
      return {
        title: language === 'es' ? 'Panel RWA y Paridad' : 'RWA & Parity Panel',
        summary: language === 'es' ? 'Comparativa de emisores, paridad stable y PnL.' : 'Issuer spreads, stable parity and PnL.',
        blocks: [
          { id: 'b1', mode: 'full1', cells: [{ id: 'c1', span: 2, visualization: 'rwa-gecko-vault-v1' }] },
          {
            id: 'b2',
            mode: 'row2',
            cells: [
              { id: 'c2', span: 1, visualization: 'peg-parity-v1' },
              { id: 'c3', span: 1, visualization: 'pnl-segmented-ring-v1' },
            ],
          },
        ],
      };
    }
    return {
      title: language === 'es' ? 'Radar Degen y Profundidad' : 'Degen Depth & Whale Radar',
      summary: language === 'es' ? 'Riesgo de liquidez, concentración de ballenas y flujo.' : 'Exit depth, whale concentration and flow.',
      blocks: [
        { id: 'b1', mode: 'full1', cells: [{ id: 'c1', span: 2, visualization: 'depth-cockpit-panel-v1' }] },
        {
          id: 'b2',
          mode: 'row2',
          cells: [
            { id: 'c2', span: 1, visualization: 'whale-bridge-v1' },
            {
              id: 'c3',
              span: 1,
              visualization: 'token-pulse-reactor-v1',
              tokenSymbol: lead?.symbol,
              tokenMint: lead?.mint,
              pool: lead?.pool,
            },
          ],
        },
      ],
    };
  }

  private normalizeBlocks(
    rawBlocks: any[],
    wallet: Awaited<ReturnType<AiMosaicService['loadWalletContext']>>,
    catalogMap: Map<string, VisualizationSeed>,
  ) {
    const validModes = new Set<string>(MOSAIC_MODES);
    const usedCategories = new Set<string>();
    const defaultToken = wallet.tokens[0];
    const blocks: any[] = [];
    const charts: any[] = [];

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
        const matchedToken =
          wallet.tokens.find(
            (t) =>
              t.mint === rawChart?.tokenMint ||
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
        if (matchedToken) {
          chart.tokenMint = matchedToken.mint;
          chart.tokenSymbol = matchedToken.symbol;
        }
        if (spec.id === 'news-flash-v1' && wallet.address && !chart.portfolioWallet) {
          chart.portfolioWallet = wallet.address;
        }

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

  async generateMosaic(input: { wallet?: string; prompt?: string; language?: 'es' | 'en' }) {
    const language = input.language === 'en' ? 'en' : 'es';
    const wallet = await this.loadWalletContext(input.wallet);

    const [walletCatalog, discoveryCatalog] = await Promise.all([
      this.visualizationsService.listContext({ walletType: wallet.walletType }),
      this.visualizationsService.listContext({ scope: 'market_discovery' }),
    ]);

    const mergedById = new Map<string, VisualizationSeed>();
    for (const item of [...walletCatalog, ...discoveryCatalog]) {
      const seed = VISUALIZATIONS_SEED.find((s) => s.id === item.id);
      if (seed) mergedById.set(seed.id, seed);
    }
    const catalog = [...mergedById.values()];
    const allSeedMap = new Map(VISUALIZATIONS_SEED.map((s) => [s.id, s]));

    const aiResponse = await this.askDeepSeek({
      prompt: input.prompt,
      language,
      wallet,
      catalog,
    });

    const raw =
      aiResponse && Array.isArray(aiResponse.blocks) && aiResponse.blocks.length > 0
        ? aiResponse
        : this.buildFallbackRaw(wallet, language);

    let normalized = this.normalizeBlocks(raw.blocks, wallet, allSeedMap);
    if (normalized.blocks.length === 0) {
      const fb = this.buildFallbackRaw(wallet, language);
      normalized = this.normalizeBlocks(fb.blocks, wallet, allSeedMap);
    }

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
