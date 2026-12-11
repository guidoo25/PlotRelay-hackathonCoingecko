import {
  BadGatewayException,
  BadRequestException,
  Injectable,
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

  async quote(params: {
    inputMint: string;
    outputMint: string;
    amount: string;
    slippageBps?: number;
  }) {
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
      response = await fetch(url, {
        headers: this.headers(),
        signal: AbortSignal.timeout(10_000),
      });
    } catch {
      throw new BadGatewayException('Jupiter quote service unavailable');
    }

    const bodyText = await response.text();
    let payload: JupiterQuoteResponse & { error?: string; message?: string };
    try {
      payload = bodyText ? JSON.parse(bodyText) : {};
    } catch {
      throw new BadGatewayException('Invalid response from Jupiter quote');
    }

    if (!response.ok) {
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
    let response: Response;
    try {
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
