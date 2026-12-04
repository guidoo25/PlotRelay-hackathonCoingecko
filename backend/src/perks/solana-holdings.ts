import { BadGatewayException, Injectable } from '@nestjs/common';

type ParsedAccount = { account: { owner: string; data: { parsed: {
  type: string; info: { mint: string; owner: string; tokenAmount: { amount: string; decimals: number } };
} } } };

@Injectable()
export class SolanaHoldings {
  async balance(wallet: string, mint: string) {
    try {
      const response = await fetch(process.env.SOLANA_RPC_URL || 'https://api.mainnet-beta.solana.com', {
        method: 'POST', headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ jsonrpc: '2.0', id: 1, method: 'getTokenAccountsByOwner',
          params: [wallet, { mint }, { encoding: 'jsonParsed', commitment: 'finalized' }] }),
        signal: AbortSignal.timeout(8000),
      });
      if (!response.ok) throw new Error('RPC HTTP error');
      const payload = await response.json() as {
        error?: unknown; result?: { context: { slot: number }; value: ParsedAccount[] };
      };
      const result = payload.result;
      if (payload.error || !result || !Number.isSafeInteger(result.context?.slot) || !Array.isArray(result.value)) {
        throw new Error('Invalid RPC result');
      }
      let amount = 0n;
      let decimals: number | null = null;
      for (const entry of result.value) {
        const parsed = entry.account?.data?.parsed;
        const info = parsed?.info;
        const quantity = info?.tokenAmount;
        if (!['TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA', 'TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb'].includes(entry.account?.owner)
          || parsed?.type !== 'account' || info?.owner !== wallet || info?.mint !== mint
          || !quantity || !/^\d+$/.test(quantity.amount) || !Number.isInteger(quantity.decimals)
          || quantity.decimals < 0 || quantity.decimals > 255
          || (decimals !== null && decimals !== quantity.decimals)) throw new Error('Invalid token account');
        amount += BigInt(quantity.amount);
        decimals = quantity.decimals;
      }
      return { amount, decimals, slot: result.context.slot };
    } catch {
      throw new BadGatewayException('Solana balance could not be verified. Try again.');
    }
  }
}

export function qualifies(amount: bigint, decimals: number | null, minimum: string): boolean {
  if (decimals === null) return false;
  const [whole, fraction = ''] = minimum.split('.');
  const required = BigInt(whole + fraction);
  return amount * 10n ** BigInt(fraction.length) >= required * 10n ** BigInt(decimals);
}
