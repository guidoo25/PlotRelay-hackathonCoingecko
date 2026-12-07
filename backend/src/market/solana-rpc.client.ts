import { BadGatewayException, Injectable } from '@nestjs/common';

@Injectable()
export class SolanaRpcClient {
  async call<T>(method: string, params: unknown[]): Promise<T> {
    try {
      const response = await fetch(process.env.SOLANA_RPC_URL || 'https://api.mainnet-beta.solana.com', {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params }),
        signal: AbortSignal.timeout(8000),
      });
      if (!response.ok) throw new Error('RPC HTTP error');
      const payload = await response.json() as { result?: T; error?: unknown };
      if (payload.error || payload.result === undefined) throw new Error('RPC result missing');
      return payload.result;
    } catch {
      throw new BadGatewayException('Solana RPC unavailable');
    }
  }
}
