import { BadGatewayException, Injectable } from '@nestjs/common';
import { canonicalWallet } from '../auth/signatures';
import { CoinGeckoClient } from './coingecko.client';
import { SolanaRpcClient } from './solana-rpc.client';

type StakeAccount = {
  pubkey: string;
  account: { data: { parsed: { info?: { stake?: { delegation?: {
    stake: string; activationEpoch: string; deactivationEpoch: string;
  } } } } } };
};

const stakeProgram = 'Stake11111111111111111111111111111111111111';
const activeUntil = '18446744073709551615';

function decimal(value: unknown): number | null {
  if (typeof value !== 'number' && (typeof value !== 'string' || !value.trim())) return null;
  const result = Number(value);
  return Number.isFinite(result) ? result : null;
}

@Injectable()
export class WalletSources {
  constructor(private readonly market: CoinGeckoClient, private readonly solana: SolanaRpcClient) {}

  async pnl(address: string) {
    const wallet = canonicalWallet(address);
    const balancesRes = await this.market.get('wallets/' + wallet + '/balances', {
      networks: 'solana',
    });
    const rawBalances: { address?: string; token_type?: string; value_usd?: unknown }[] =
      balancesRes?.data?.attributes?.balances ?? [];

    const mintOf = (asset: (typeof rawBalances)[number]) =>
      asset.token_type === 'native'
        ? 'So11111111111111111111111111111111111111112'
        : (asset.address ?? '');

    const top12 = rawBalances
      .map((asset) => ({
        mint: mintOf(asset),
        valueUsd: decimal(asset.value_usd) ?? 0,
      }))
      .filter((item) => item.mint.length >= 32 && item.valueUsd >= 1)
      .sort((a, b) => b.valueUsd - a.valueUsd)
      .slice(0, 12);

    if (top12.length === 0) {
      return {
        realizedUsd: 0,
        unrealizedUsd: 0,
        period: '24h',
        profitableRealizedTokens: 0,
        winCount: 0,
        lossCount: 0,
        hasStreakBonus: false,
        pnlSummaryText: '$0 (24h) · 0 UP / 0 DOWN',
        totalUsd: 0,
      };
    }

    const uniqueMints = [...new Set(top12.map((t) => t.mint))];
    const multiRes = await this.market.get('networks/solana/tokens/multi/' + uniqueMints.join(','), {
      include: 'top_pools',
    });
    const includedPools = new Map<string, any>();
    for (const inc of multiRes?.included ?? []) {
      if (inc?.type === 'pool' && typeof inc?.id === 'string') {
        includedPools.set(inc.id, inc.attributes);
      }
    }
    const h24ByMint = new Map<string, number>();
    for (const item of multiRes?.data ?? []) {
      const attrs = item?.attributes;
      const addr = attrs?.address;
      let h24 = decimal(attrs?.price_change_percentage?.h24);
      if (h24 === null) {
        const poolId = item?.relationships?.top_pools?.data?.[0]?.id;
        if (typeof poolId === 'string') {
          h24 = decimal(includedPools.get(poolId)?.price_change_percentage?.h24);
        }
      }
      if (typeof addr === 'string' && h24 !== null) {
        h24ByMint.set(addr, h24);
      }
    }

    let winCount = 0;
    let lossCount = 0;
    let totalUsd = 0;
    let change24hUsd = 0;

    for (const token of top12) {
      totalUsd += token.valueUsd;
      const h24 = h24ByMint.get(token.mint);
      if (h24 === undefined) continue;
      if (h24 >= 0) winCount++;
      else lossCount++;
      if (100 + h24 > 0) {
        change24hUsd += token.valueUsd * (h24 / (100 + h24));
      }
    }

    const activeCount = winCount + lossCount;
    const hasStreakBonus = winCount >= 8 || (activeCount > 0 && winCount / activeCount > 0.65);
    const roundedChange = Math.round(change24hUsd);
    const sign = roundedChange >= 0 ? '+' : '-';
    const pnlSummaryText = `${sign}$${Math.abs(roundedChange).toLocaleString('en-US')} (24h) · ${winCount} UP / ${lossCount} DOWN`;

    return {
      realizedUsd: 0,
      unrealizedUsd: Number(change24hUsd.toFixed(2)),
      period: '24h',
      profitableRealizedTokens: winCount,
      winCount,
      lossCount,
      hasStreakBonus,
      pnlSummaryText,
      totalUsd: Number(totalUsd.toFixed(2)),
    };
  }

  async protection(address: string) {
    const wallet = canonicalWallet(address);
    const balancesRes = await this.market.get('wallets/' + wallet + '/balances', {
      networks: 'solana',
    });
    const rawBalances: { address?: string; symbol?: string; token_type?: string; value_usd?: unknown; image_url?: string }[] =
      balancesRes?.data?.attributes?.balances ?? [];

    const mintOf = (asset: (typeof rawBalances)[number]) =>
      asset.token_type === 'native'
        ? 'So11111111111111111111111111111111111111112'
        : (asset.address ?? '');

    const top4 = rawBalances
      .map((asset) => ({
        mint: mintOf(asset),
        symbol: asset.symbol ?? '',
        valueUsd: decimal(asset.value_usd) ?? 0,
        imageUrl: asset.image_url ?? null,
      }))
      .filter((item) => item.mint.length >= 32 && item.valueUsd >= 1)
      .sort((a, b) => b.valueUsd - a.valueUsd)
      .slice(0, 4);

    const infos = await Promise.all(
      top4.map((t) =>
        this.market.get('networks/solana/tokens/' + t.mint + '/info').catch(() => null),
      ),
    );

    const slots = top4.map((token, idx) => {
      const attrs = infos[idx]?.data?.attributes;
      const gtScore = decimal(attrs?.gt_score);
      const mintAuth = attrs?.mint_authority;
      const freezeAuth = attrs?.freeze_authority;
      const top10Pct = decimal(attrs?.holders?.top_10_holders_percentage);
      const hasMintAuth = typeof mintAuth === 'string' && mintAuth.trim().length > 0;
      const hasFreezeAuth = typeof freezeAuth === 'string' && freezeAuth.trim().length > 0;
      const isBroken =
        (gtScore !== null && gtScore < 40) ||
        hasMintAuth ||
        hasFreezeAuth ||
        (top10Pct !== null && top10Pct > 50);

      const ticker =
        (typeof attrs?.symbol === 'string' && attrs.symbol.trim()) ||
        token.symbol ||
        token.mint.slice(0, 4);

      return {
        ticker: ticker.toUpperCase(),
        gtScore: gtScore !== null ? Math.round(gtScore) : 0,
        scoreText: gtScore !== null ? `GT ${Math.round(gtScore)}` : 'GT --',
        isBroken,
        imageUrl: (typeof attrs?.image_url === 'string' ? attrs.image_url : null) ?? token.imageUrl,
      };
    });

    const brokenCount = slots.filter((s) => s.isBroken).length;
    const headerTitle =
      brokenCount > 0
        ? `${slots.length}/4 auditados · ${brokenCount} ${brokenCount === 1 ? 'alerta' : 'alertas'}`
        : `${slots.length}/4 sin alertas`;

    return { headerTitle, slots };
  }

  async xray(address: string) {
    const wallet = canonicalWallet(address);
    const balancesRes = await this.market.get('wallets/' + wallet + '/balances', {
      networks: 'solana',
    });
    const rawBalances: { address?: string; symbol?: string; value_usd?: unknown; image_url?: string }[] =
      balancesRes?.data?.attributes?.balances ?? [];

    const parsed = rawBalances.map((asset) => ({
      symbol: (asset.symbol ?? '').trim() || (asset.address ?? '').slice(0, 4),
      valueUsd: decimal(asset.value_usd) ?? 0,
      imageUrl: asset.image_url ?? null,
    }));

    const liquid = parsed.filter((a) => a.valueUsd >= 10).sort((a, b) => b.valueUsd - a.valueUsd);
    const dust = parsed.filter((a) => a.valueUsd < 10).sort((a, b) => b.valueUsd - a.valueUsd);

    const liquidValueUsd = liquid.reduce((sum, a) => sum + a.valueUsd, 0);
    const totalUsd = parsed.reduce((sum, a) => sum + a.valueUsd, 0);
    const cleanRatio = totalUsd > 0 ? Math.round((liquidValueUsd / totalUsd) * 100) : 100;

    return {
      headerTitle: `${liquid.length} reales · ${dust.length} dust`,
      liquidValueUsd: Number(liquidValueUsd.toFixed(2)),
      liquidCount: liquid.length,
      dustCount: dust.length,
      cleanRatio: Math.max(0, Math.min(100, cleanRatio)),
      hasDustOverflow: dust.length >= 5,
      realCoins: liquid.slice(0, 6),
      dustCoins: dust.slice(0, 6),
    };
  }

  async staking(address: string) {
    const wallet = canonicalWallet(address);
    const accounts = await this.solana.call<StakeAccount[]>('getProgramAccounts', [
      stakeProgram, { encoding: 'jsonParsed', commitment: 'finalized', filters: [
        { memcmp: { offset: 44, bytes: wallet } },
      ] },
    ]);
    if (!Array.isArray(accounts)) throw new BadGatewayException('Solana stake accounts unavailable');
    const positions = accounts.flatMap(({ pubkey, account }) => {
      const stake = account.data?.parsed?.info?.stake?.delegation;
      const delegatedLamports = decimal(stake?.stake);
      if (!stake || delegatedLamports === null || delegatedLamports <= 0) return [];
      return [{ address: pubkey, delegatedLamports, activationEpoch: Number(stake.activationEpoch),
        deactivationEpoch: stake.deactivationEpoch }];
    }).sort((a, b) => b.delegatedLamports - a.delegatedLamports || a.address.localeCompare(b.address));
    if (!positions.length) return { positions: [] };
    const { epoch } = await this.solana.call<{ epoch: number }>('getEpochInfo', [{ commitment: 'finalized' }]);
    const largest = positions[0];
    const [reward] = await this.solana.call<({ amount: number; epoch: number } | null)[]>('getInflationReward', [
      [largest.address], { commitment: 'finalized', epoch: Math.max(0, epoch - 1) },
    ]).catch(() => [null]);
    return {
      positions: positions.map(position => {
        const deactivation = position.deactivationEpoch;
        const status = deactivation !== activeUntil
          ? Number(deactivation) < epoch ? 'inactive' : 'deactivating'
          : position.activationEpoch >= epoch ? 'activating' : 'delegated';
        return {
          address: position.address, stakeSol: position.delegatedLamports / 1e9, status,
          rewardSol: position.address === largest.address && reward ? reward.amount / 1e9 : null,
          rewardEpoch: position.address === largest.address && reward ? reward.epoch : null,
        };
      }),
    };
  }
}
