import {
  BadGatewayException,
  BadRequestException,
  Injectable, HttpException,
} from '@nestjs/common';
import { SolanaRpcClient } from './solana-rpc.client';

const WSOL_MINT = 'So11111111111111111111111111111111111111112';
const USDC_MINT = 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v';

type JupiterRouteStep = {
  swapInfo?: {
    label?: string;
  };
};

type JupiterQuoteResponse = {
  inputMint?: string;
  outputMint?: string;
  inAmount?: string;
  outAmount?: string;
  otherAmountThreshold?: string;
  slippageBps?: number;
  priceImpactPct?: string;
  routePlan?: JupiterRouteStep[];
  [key: string]: unknown;
};

type JupiterSwapResponse = {
  swapTransaction?: string;
  lastValidBlockHeight?: number;
};

type QuoteInput = { inputMint: string; outputMint: string; amount: string; slippageBps?: number };
type QuoteResult = {
  inputMint: string; outputMint: string; inAmount: string; outAmount: string;
  otherAmountThreshold: string | null; outputDecimals: number | null; slippageBps: number;
  priceImpactPct: number | null; routes: string[]; quoteResponse: JupiterQuoteResponse;
};

@Injectable()
export class JupiterService {
  private readonly decimalsCache = new Map<string, number>([
    [WSOL_MINT, 9],
    [USDC_MINT, 6],
  ]);

  constructor(private readonly rpc: SolanaRpcClient) {}

  private baseUrl(): string {
    if (process.env.JUPITER_API_URL) {
      return process.env.JUPITER_API_URL.replace(/\/+$/, '');
    }
    return process.env.JUPITER_API_KEY
      ? 'https://api.jup.ag/swap/v1'
      : 'https://lite-api.jup.ag/swap/v1';
  }

  private headers(): Record<string, string> {
    const headers: Record<string, string> = {
      'content-type': 'application/json',
    };
    if (process.env.JUPITER_API_KEY) {
      headers['x-api-key'] = process.env.JUPITER_API_KEY;
    }
    return headers;
  }

  async getMintDecimals(mint: string): Promise<number | null> {
    const cached = this.decimalsCache.get(mint);
    if (cached !== undefined) return cached;
    try {
      const supply = await this.rpc.call<{ value?: { decimals?: number } }>(
        'getTokenSupply',
        [mint],
      );
      const decimals = supply?.value?.decimals;
      if (typeof decimals === 'number' && Number.isInteger(decimals) && decimals >= 0 && decimals <= 18) {
        this.decimalsCache.set(mint, decimals);
        return decimals;
      }
    } catch {
      // Best-effort: return null if RPC is unavailable
    }
    return null;
  }

  private readonly cache = new Map<string, { time: number; result: QuoteResult | null }>();
  private readonly pending = new Map<string, Promise<QuoteResult>>();
  private readonly counts = { quotes: 0, swaps: 0, hits: 0, joined: 0, limited: 0, skipped: 0 };
  private blockedUntil = 0;
  private strikes = 0;

  stats() {
    return { ...this.counts, pending: this.pending.size, entries: this.cache.size,
      cooldownMs: Math.max(0, this.blockedUntil - Date.now()) };
  }

  private checkBudget() {
    if (Date.now() < this.blockedUntil) {
      this.counts.skipped++;
      throw new HttpException('Jupiter busy', 429);
    }
  }

  private checkLimit(response: Response) {
    if (response.status === 429) {
      this.counts.limited++;
      if (Date.now() >= this.blockedUntil) this.strikes = Math.min(5, this.strikes + 1);
      const header = response.headers.get('retry-after') ?? '';
      const retry = /^\d+$/.test(header) ? Number(header) * 1000 : Date.parse(header) - Date.now();
      const wait = Math.max(30_000 * 2 ** (this.strikes - 1), retry || 0);
      this.blockedUntil = Math.max(this.blockedUntil, Date.now() + wait);
      throw new HttpException('Jupiter busy', 429);
    }
    if (response.ok && Date.now() >= this.blockedUntil) this.strikes = 0;
  }

  private save(key: string, result: QuoteResult | null, time: number) {
    this.cache.delete(key);
    if (this.cache.size >= 2000) this.cache.delete(this.cache.keys().next().value!);
    this.cache.set(key, { result, time });
  }

  async quote(params: QuoteInput, mode = 'live') {
    const key = [params.inputMint, params.outputMint, params.amount, params.slippageBps ?? 50].join(':');
    const now = Date.now();
    const entry = this.cache.get(key);
    if (entry && entry.result === null && now - entry.time < 120_000) {
      this.counts.hits++;
      throw new HttpException('No route', 422);
    }
    const shared = mode === 'preview' || mode === 'comparison';
    if (shared && entry?.result && now - entry.time < (mode === 'comparison' ? 30_000 : 5000)) {
      this.counts.hits++;
      return entry.result;
    }
    const pending = shared && this.pending.get(key);
    if (pending) {
      this.counts.joined++;
      return pending;
    }
    this.checkBudget();
    const task = this.fetchQuote(params);
    if (shared) this.pending.set(key, task);
    try {
      const result = await task;
      if (shared) this.save(key, result, now);
      return result;
    } catch (e) {
      if (e instanceof HttpException && e.getStatus() === 422) this.save(key, null, Date.now());
      throw e;
    } finally {
      if (shared) this.pending.delete(key);
    }
  }

  private async fetchQuote(params: QuoteInput): Promise<QuoteResult> {
    if (params.inputMint === params.outputMint) {
      throw new BadRequestException('inputMint and outputMint must differ');
    }
    const slippageBps = params.slippageBps ?? 50;
    const url = new URL(`${this.baseUrl()}/quote`);
    url.searchParams.set('inputMint', params.inputMint);
    url.searchParams.set('outputMint', params.outputMint);
    url.searchParams.set('amount', params.amount);
    url.searchParams.set('slippageBps', String(slippageBps));

    let response: Response;
    try {
      this.counts.quotes++;
      response = await fetch(url, {
        headers: this.headers(),
        signal: AbortSignal.timeout(10_000),
      });
    } catch {
      throw new BadGatewayException('Jupiter quote service unavailable');
    }

    this.checkLimit(response);
    const bodyText = await response.text();
    let payload: JupiterQuoteResponse & { error?: string; message?: string };
    try {
      payload = bodyText ? JSON.parse(bodyText) : {};
    } catch {
      throw new BadGatewayException('Invalid response from Jupiter quote');
    }

    if (!response.ok) {
      if ([400, 404, 422].includes(response.status) &&
          /COULD_NOT_FIND_ANY_ROUTE|TOKEN_NOT_TRADABLE|NO_ROUTES_FOUND|could not find any route|no route found|not tradable/i
            .test([payload.errorCode, payload.error, payload.message].join(' '))) {
        throw new HttpException('No route', 422);
      }
      const message = payload.error || payload.message || `Jupiter quote failed (${response.status})`;
      if (response.status >= 400 && response.status < 500) {
        throw new BadRequestException(message);
      }
      throw new BadGatewayException(message);
    }

    if (!payload.outAmount) {
      throw new BadGatewayException('Jupiter quote missing outAmount');
    }

    const outputDecimals = await this.getMintDecimals(params.outputMint);
    const routes = Array.from(
      new Set(
        (payload.routePlan ?? [])
          .map((step) => step.swapInfo?.label?.trim())
          .filter((label): label is string => Boolean(label)),
      ),
    );
    const impact = Number(payload.priceImpactPct);

    return {
      inputMint: payload.inputMint ?? params.inputMint,
      outputMint: payload.outputMint ?? params.outputMint,
      inAmount: payload.inAmount ?? params.amount,
      outAmount: payload.outAmount,
      otherAmountThreshold: payload.otherAmountThreshold ?? null,
      outputDecimals,
      slippageBps: payload.slippageBps ?? slippageBps,
      priceImpactPct: Number.isFinite(impact) ? impact : null,
      routes,
      quoteResponse: payload,
    };
  }

  async swap(params: {
    quoteResponse: Record<string, unknown>;
    userPublicKey: string;
  }) {
    this.checkBudget();
    let response: Response;
    try {
      this.counts.swaps++;
      response = await fetch(`${this.baseUrl()}/swap`, {
        method: 'POST',
        headers: this.headers(),
        body: JSON.stringify({
          quoteResponse: params.quoteResponse,
          userPublicKey: params.userPublicKey,
          wrapAndUnwrapSol: true,
          dynamicComputeUnitLimit: true,
          prioritizationFeeLamports: 'auto',
        }),
        signal: AbortSignal.timeout(12_000),
      });
    } catch {
      throw new BadGatewayException('Jupiter swap service unavailable');
    }

    this.checkLimit(response);
    const bodyText = await response.text();
    let payload: JupiterSwapResponse & { error?: string; message?: string };
    try {
      payload = bodyText ? JSON.parse(bodyText) : {};
    } catch {
      throw new BadGatewayException('Invalid response from Jupiter swap');
    }

    if (!response.ok) {
      const message = payload.error || payload.message || `Jupiter swap failed (${response.status})`;
      if (response.status >= 400 && response.status < 500) {
        throw new BadRequestException(message);
      }
      throw new BadGatewayException(message);
    }

    if (!payload.swapTransaction) {
      throw new BadGatewayException('Jupiter swap missing transaction');
    }

    return {
      swapTransaction: payload.swapTransaction,
      lastValidBlockHeight: payload.lastValidBlockHeight ?? null,
    };
  }
}
