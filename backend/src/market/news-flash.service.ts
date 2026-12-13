import { Injectable } from '@nestjs/common';
import { canonicalWallet } from '../auth/signatures';
import { CoinGeckoClient } from './coingecko.client';

type NewsArticle = {
  title?: string;
  url?: string;
  posted_at?: string;
  source_name?: string;
  related_coin_ids?: string[];
};

export type NewsFlashResponse = {
  noData?: boolean;
  paperTitle: string;
  tokenSymbol: string;
  priceDeltaText: string;
  headlineText: string;
  sentimentState: 0 | 1 | 2;
  sourceText: string;
  tokenLogoUrl: string | null;
  articleUrl: string | null;
  postedAt: string | null;
  coinId: string;
};

const MINT_TO_COIN_ID: Record<string, string> = {
  So11111111111111111111111111111111111111112: 'solana',
  EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v: 'usd-coin',
  Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB: 'tether',
  DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263: 'bonk',
  EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm: 'dogwifcoin',
  JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN: 'jupiter-exchange-solana',
  '4k3Dyjzvzp8eMZWUXbBCjEvwSkkk59S5iCNLY3QrkX6R': 'raydium',
  jtojtomepa8beP8AuQc6eXt5FriJwfFMwQx2v2f9mCL: 'jito-governance-token',
};

const CACHE_TTL_MS = 10 * 60 * 1000;

@Injectable()
export class NewsFlashService {
  private readonly newsCache = new Map<string, { expiresAt: number; articles: NewsArticle[] }>();
  private readonly headlineCache = new Map<string, { expiresAt: number; headlineText: string; sentimentState: 0 | 1 | 2 }>();

  constructor(private readonly client: CoinGeckoClient) {}

  async getFlash(params: { coinId?: string; wallet?: string; mint?: string }): Promise<NewsFlashResponse> {
    const asset = await this.resolveTargetAsset(params);
    const articles = asset.coinId ? await this.fetchNews(asset.coinId) : [];
    const article = this.pickArticle(articles, asset.coinId, asset.symbol);

    const deltaText = formatDelta(asset.delta24h);
    if (!article?.title) {
      return {
        noData: !asset.coinId,
        paperTitle: 'SOLANA DAILY',
        tokenSymbol: asset.symbol,
        priceDeltaText: deltaText,
        headlineText: !asset.coinId ? 'NO DATA' : `NO FRESH ${asset.symbol} HEADLINES`.slice(0, 42),
        sentimentState: 0,
        sourceText: 'COINGECKO NEWS',
        tokenLogoUrl: asset.logoUrl,
        articleUrl: null,
        postedAt: null,
        coinId: asset.coinId,
      };
    }

    const summary = await this.summarizeHeadline(article, asset.symbol, deltaText, asset.delta24h);
    return {
      paperTitle: 'SOLANA DAILY',
      tokenSymbol: asset.symbol,
      priceDeltaText: deltaText,
      headlineText: summary.headlineText,
      sentimentState: summary.sentimentState,
      sourceText: (article.source_name || 'COINGECKO NEWS').toUpperCase().slice(0, 28),
      tokenLogoUrl: asset.logoUrl,
      articleUrl: article.url ?? null,
      postedAt: article.posted_at ?? null,
      coinId: asset.coinId,
    };
  }

  private async resolveTargetAsset(params: { coinId?: string; wallet?: string; mint?: string }) {
    if (params.wallet && !params.mint) {
      const balRes = await this.client
        .get('wallets/' + canonicalWallet(params.wallet) + '/balances', { networks: 'solana' })
        .catch(() => null);
      const balances: any[] = Array.isArray(balRes?.data?.attributes?.balances) ? balRes.data.attributes.balances : [];
      const top = [...balances]
        .filter((a) => typeof a?.symbol === 'string')
        .sort((a, b) => Math.abs(Number(b?.h24_price_change_percentage ?? 0)) - Math.abs(Number(a?.h24_price_change_percentage ?? 0)) || Number(b?.value_usd ?? 0) - Number(a?.value_usd ?? 0))[0];
      if (top) {
        const mint = top.token_type === 'native' ? 'So11111111111111111111111111111111111111112' : String(top.address || top.token_address || '');
        const sym = String(top.symbol || mint.slice(0, 6) || '—').toUpperCase();
        const mappedId = MINT_TO_COIN_ID[mint] ?? (await this.resolveCoinIdByMint(mint)) ?? '';
        const delta = Number(top.h24_price_change_percentage ?? NaN);
        return {
          coinId: params.coinId || mappedId,
          symbol: sym,
          delta24h: Number.isFinite(delta) ? delta : null,
          logoUrl: typeof top.image_url === 'string' ? top.image_url : null,
        };
      }
    }

    let coinId = params.coinId || 'solana';
    if (params.mint) {
      const mint = params.mint;
      const attrs = MINT_TO_COIN_ID[mint] ? null : (await this.client
        .get('networks/solana/tokens/' + mint, { include: 'top_pools' }).catch(() => null))?.data?.attributes;
      coinId = MINT_TO_COIN_ID[mint] || attrs?.coingecko_coin_id || (await this.resolveCoinIdByMint(mint)) || '';
      if (!coinId) return {
        coinId, symbol: String(attrs?.symbol || mint.slice(0, 6)).slice(0, 12),
        delta24h: null, logoUrl: attrs?.image_url ?? null,
      };
    } else if (params.wallet) {
      return { coinId: '', symbol: '—', delta24h: null, logoUrl: null };
    }
    const marketRes = await this.client
      .getV3('coins/markets', { vs_currency: 'usd', ids: coinId, per_page: '1' })
      .catch(() => null);
    const coin = Array.isArray(marketRes) ? marketRes.find(c => c?.id === coinId) : null;
    if (coin) {
      return {
        coinId,
        symbol: String(coin.symbol || coinId).toUpperCase(),
        delta24h: typeof coin.price_change_percentage_24h === 'number' ? coin.price_change_percentage_24h : null,
        logoUrl: typeof coin.image === 'string' ? coin.image : null,
      };
    }

    return { coinId, symbol: coinId === 'solana' ? 'SOL' : coinId.toUpperCase().slice(0, 8), delta24h: null, logoUrl: null };
  }

  private async resolveCoinIdByMint(mint?: string): Promise<string | null> {
    if (!mint || mint.length < 32) return null;
    const list = await this.client.getV3('coins/list', { include_platform: 'true' }).catch(() => null);
    if (!Array.isArray(list)) return null;
    const hit = list.find((c: any) => c?.platforms?.solana === mint);
    return typeof hit?.id === 'string' ? hit.id : null;
  }

  private async fetchNews(coinId: string): Promise<NewsArticle[]> {
    const key = coinId || 'all';
    const cached = this.newsCache.get(key);
    if (cached && cached.expiresAt > Date.now()) return cached.articles;

    const query: Record<string, string> = { per_page: '20', type: 'news' };
    if (coinId) query.coin_id = coinId;
    const res = await this.client.getV3('news', query).catch(() => null);
    const articles: NewsArticle[] = Array.isArray(res?.data) ? res.data : Array.isArray(res) ? res : [];

    this.newsCache.set(key, { expiresAt: Date.now() + CACHE_TTL_MS, articles });
    return articles;
  }

  private pickArticle(articles: NewsArticle[], coinId: string, symbol: string): NewsArticle | undefined {
    const lowerId = coinId.toLowerCase();
    return articles.find(a => a.related_coin_ids?.some(id => id.toLowerCase() === lowerId));
  }

  private async summarizeHeadline(
    article: NewsArticle,
    symbol: string,
    deltaText: string,
    delta24h: number | null,
  ): Promise<{ headlineText: string; sentimentState: 0 | 1 | 2 }> {
    const cacheKey = `${article.url || article.title}:${symbol}`;
    const cached = this.headlineCache.get(cacheKey);
    if (cached && cached.expiresAt > Date.now()) return cached;

    const apiKey = process.env.DEEPSEEK_API_KEY;
    if (apiKey && article.title) {
      const llm = await this.callDeepSeek(apiKey, article, symbol, deltaText).catch(() => null);
      if (llm) {
        this.headlineCache.set(cacheKey, { expiresAt: Date.now() + CACHE_TTL_MS, ...llm });
        return llm;
      }
    }

    const headlineText = fitHeadline(article.title || '');
    const sentimentState = inferSentiment(article.title || '', delta24h);
    const fallback = { headlineText, sentimentState };
    this.headlineCache.set(cacheKey, { expiresAt: Date.now() + CACHE_TTL_MS, ...fallback });
    return fallback;
  }

  private async callDeepSeek(
    apiKey: string,
    article: NewsArticle,
    symbol: string,
    deltaText: string,
  ): Promise<{ headlineText: string; sentimentState: 0 | 1 | 2 } | null> {
    const response = await fetch('https://api.deepseek.com/chat/completions', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${apiKey}`,
      },
      body: JSON.stringify({
        model: 'deepseek-chat',
        temperature: 0.2,
        response_format: { type: 'json_object' },
        messages: [
          {
            role: 'system',
            content:
              'Return ONLY a JSON object with keys headlineText (uppercase string, 1 to 42 chars including spaces, factual summary of the article) and sentimentState (0=neutral, 1=bullish/positive, 2=bearish/alert). Never invent facts.',
          },
          {
            role: 'user',
            content: JSON.stringify({
              tokenSymbol: symbol,
              priceDeltaText: deltaText,
              sourceText: article.source_name || 'COINGECKO NEWS',
              title: article.title,
            }),
          },
        ],
      }),
      signal: AbortSignal.timeout(6000),
    });
    if (!response.ok) return null;
    const payload = (await response.json()) as any;
    const raw = payload?.choices?.[0]?.message?.content;
    if (typeof raw !== 'string') return null;
    const parsed = JSON.parse(raw);
    const headlineText = fitHeadline(String(parsed?.headlineText || article.title || ''));
    const rawState = Number(parsed?.sentimentState);
    const sentimentState: 0 | 1 | 2 = rawState === 1 || rawState === 2 ? rawState : 0;
    return { headlineText, sentimentState };
  }
}

function fitHeadline(raw: string): string {
  const clean = raw.replace(/\s+/g, ' ').trim().toUpperCase();
  if (clean.length <= 42) return clean || 'CRYPTO MARKET UPDATE';
  const words = clean.split(' ');
  let out = '';
  for (const w of words) {
    const next = out ? `${out} ${w}` : w;
    if (next.length > 42) break;
    out = next;
  }
  return out || clean.slice(0, 42).trim();
}

function formatDelta(delta: number | null): string {
  if (delta === null || !Number.isFinite(delta)) return '—';
  const sign = delta >= 0 ? '+' : '';
  return `${sign}${delta.toFixed(1)}%`;
}

function inferSentiment(title: string, delta24h: number | null): 0 | 1 | 2 {
  const lower = title.toLowerCase();
  if (/(hack|exploit|crash|plunge|sec |lawsuit|ban|liquidation|scam|rug|drop|fall|alert)/.test(lower)) return 2;
  if (/(surge|rally|etf|inflow|record|breakout|launch|partnership|soar|gain|bull)/.test(lower)) return 1;
  if (delta24h !== null) {
    if (delta24h >= 3) return 1;
    if (delta24h <= -3) return 2;
  }
  return 0;
}
