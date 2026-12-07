import { Injectable } from '@nestjs/common';
import { canonicalWallet } from '../auth/signatures';
import { CoinGeckoClient } from './coingecko.client';

const mintPattern = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;
const wrappedSol = 'So11111111111111111111111111111111111111112';

type Position = { address: string; symbol: string; value_usd: string; token_type?: string };
type Relation = { id: string };
type Token = {
  attributes: { address: string; image_url?: string };
  relationships?: { top_pools?: { data?: Relation[] } };
};
type Pool = {
  id: string;
  attributes: { reserve_in_usd?: string; transactions?: { h1?: { buys: number; sells: number } } };
  relationships?: { base_token?: { data?: Relation } };
};

@Injectable()
export class WalletOrderFlow {
  constructor(private readonly market: CoinGeckoClient) {}

  async forWallet(address: string) {
    const balances = await this.market.get('wallets/' + canonicalWallet(address) + '/balances', {
      networks: 'solana',
    });
    const assets = new Map<string, Position>();
    const positions = (balances?.data?.attributes?.balances ?? []) as Position[];
    for (const asset of positions.slice().sort((a, b) => Number(b.value_usd || 0) - Number(a.value_usd || 0))) {
      const mint = asset.token_type === 'native' ? wrappedSol : asset.address;
      if (Number(asset.value_usd) > 0 && mintPattern.test(mint) && !assets.has(mint)) assets.set(mint, asset);
      if (assets.size === 6) break;
    }
    if (assets.size === 0) return { tokens: [] };
    const metadata = await this.market.get('networks/solana/tokens/multi/' + [...assets.keys()].join(','));
    const tokens = new Map((metadata?.data as Token[] ?? []).map(token => [token.attributes.address, token]));
    const poolIds = [...new Set([...tokens.values()].flatMap(token =>
      (token.relationships?.top_pools?.data ?? []).slice(0, 3).map(pool => pool.id),
    ))].filter(id => id.startsWith('solana_') && mintPattern.test(id.slice(7)));
    const pools = new Map<string, Pool>();
    for (let index = 0; index < poolIds.length; index += 12) {
      const addresses = poolIds.slice(index, index + 12).map(id => id.slice(7));
      const response = await this.market.get('networks/solana/pools/multi/' + addresses.join(','));
      for (const pool of response?.data as Pool[] ?? []) pools.set(pool.id, pool);
    }
    return {
      tokens: [...assets].map(([mint, asset]) => {
        const token = tokens.get(mint);
        const pool = (token?.relationships?.top_pools?.data ?? [])
          .map(entry => pools.get(entry.id))
          .filter((entry): entry is Pool => entry?.relationships?.base_token?.data?.id === 'solana_' + mint)
          .sort((a, b) => Number(b.attributes.reserve_in_usd ?? 0) - Number(a.attributes.reserve_in_usd ?? 0))[0];
        const hour = pool?.attributes.transactions?.h1;
        return {
          mint, symbol: asset.symbol, image_url: token?.attributes.image_url,
          poolAddress: pool?.id.slice(7),
          buys: hour && Number.isSafeInteger(hour.buys) && hour.buys >= 0 ? hour.buys : null,
          sells: hour && Number.isSafeInteger(hour.sells) && hour.sells >= 0 ? hour.sells : null,
        };
      }),
    };
  }
}
