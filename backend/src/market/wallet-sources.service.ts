import { authority, topTen } from './trade-signals';
import { gapCandidates, portfolioGaps, type CandidateQuote, type GapHolding } from './portfolio-gaps';
import { holderStadium } from './holder-stadium';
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

const STABLE_SYMBOLS = new Set(['USDC', 'USDT', 'PYUSD', 'USDS', 'USDG', 'DAI', 'FDUSD', 'UXD']);
const MAJOR_SYMBOLS = new Set([
  'SOL', 'WSOL', 'JITOSOL', 'MSOL', 'BSOL', 'INF', 'JUP', 'RAY', 'PYTH',
  'JTO', 'RENDER', 'HNT', 'W', 'BTC', 'WBTC', 'CBBTC', 'ETH', 'WETH', 'ORCA',
]);
const RWA_EXTRA_SYMBOLS = new Set(['USDY', 'OUSG', 'PAXG', 'XAUT', 'TBILL']);

function classifyDnaCategory(symbol: string): 'RWA' | 'STABLE' | 'MAJOR' | 'MEME' {
  const upper = symbol.trim().toUpperCase();
  if (STABLE_SYMBOLS.has(upper)) return 'STABLE';
  if (RWA_EXTRA_SYMBOLS.has(upper) || (symbol.trim().length >= 3 && symbol.trim().endsWith('x'))) return 'RWA';
  if (MAJOR_SYMBOLS.has(upper)) return 'MAJOR';
  return 'MEME';
}

function liquidityScore(reserveUsd: number | null, mcapUsd: number | null): number | null {
  if (reserveUsd === null || reserveUsd < 0) return null;
  if (reserveUsd === 0) return 0;
  const depthScore = Math.min(60, Math.log10(Math.max(100, reserveUsd)) * 11);
  const ratio = mcapUsd && mcapUsd > 0 ? (reserveUsd / mcapUsd) * 100 : 2;
  const ratioScore = Math.min(40, ratio * 3);
  return Math.max(5, Math.min(100, Math.round(depthScore + ratioScore)));
}

@Injectable()
export class WalletSources {
  // Only remember confirmed empty results from normal widget requests.
  private readonly emptyUntil = new Map<string, number>();

  private recentlyEmpty(wallet: string): boolean {
    return (this.emptyUntil.get(wallet) ?? 0) > Date.now();
  }

  private rememberBalances(wallet: string, balances: unknown, count: number) {
    if (!Array.isArray(balances)) return;
    this.emptyUntil.delete(wallet);
    if (count || balances.length) return;
    if (this.emptyUntil.size >= 2000) {
      const oldest = this.emptyUntil.keys().next().value;
      if (oldest) this.emptyUntil.delete(oldest);
    }
    this.emptyUntil.set(wallet, Date.now() + 30_000);
  }

  private readonly infoCache = new Map<string, { expiresAt: number; attrs: any }>();

  constructor(private readonly market: CoinGeckoClient, private readonly solana: SolanaRpcClient) {}

  private async cachedTokenInfo(mint: string): Promise<any> {
    const hit = this.infoCache.get(mint);
    if (hit && hit.expiresAt > Date.now()) return hit.attrs;
    const res = await this.market.get('networks/solana/tokens/' + mint + '/info').catch(() => null);
    const attrs = res?.data?.attributes ?? null;
    this.infoCache.set(mint, { expiresAt: Date.now() + 3 * 60 * 1000, attrs });
    return attrs;
  }

  async holders(mint: string) {
    const [history, metadata] = await Promise.all([
      this.market.get('networks/solana/tokens/' + mint + '/holders_chart', { days: '30' }).catch(() => null),
      this.cachedTokenInfo(mint),
    ]);
    return holderStadium(mint, history?.data?.attributes?.token_holders_list, metadata);
  }

  async opportunities(address: string) {
    const wallet = canonicalWallet(address);
    const balances = await this.market.get('wallets/' + wallet + '/balances', { networks: 'solana' });
    const holdings: GapHolding[] = [];
    for (const asset of balances?.data?.attributes?.balances ?? []) {
      const usd = decimal(asset.value_usd);
      if (usd === null || usd <= 0) continue;
      const mint = asset.token_type === 'native' ? 'So11111111111111111111111111111111111111112' : asset.address;
      if (typeof mint !== 'string') continue;
      const symbol = (typeof asset.symbol === 'string' ? asset.symbol : '').trim();
      const candidateIndex = gapCandidates.findIndex(candidate => candidate.mint === mint);
      const category = candidateIndex === 0 ? 'STABLE' : candidateIndex === 1 ? 'RWA'
        : candidateIndex >= 2 ? 'MAJOR' : classifyDnaCategory(symbol);
      holdings.push({ mint, symbol, usd, category });
    }
    if (!holdings.length) return portfolioGaps(holdings, null, new Map());

    const [quotes, stake] = await Promise.all([
      this.market.get('networks/solana/tokens/multi/' + gapCandidates.map(candidate => candidate.mint).join(','), { include: 'top_pools' }).catch(() => null),
      holdings.some(asset => ['JITOSOL', 'MSOL', 'BSOL', 'INF'].includes(asset.symbol.toUpperCase()))
        ? Promise.resolve(null)
        : this.staking(wallet).catch(() => null),
    ]);
    const pools = new Map<string, any>();
    for (const pool of quotes?.included ?? []) {
      if (pool?.type === 'pool') pools.set(pool.id, pool.attributes);
    }
    const byMint = new Map<string, CandidateQuote>();
    for (const item of quotes?.data ?? []) {
      const attrs = item.attributes;
      if (typeof attrs?.address !== 'string') continue;
      const pool = pools.get(item.relationships?.top_pools?.data?.[0]?.id);
      byMint.set(attrs.address, {
        price: decimal(attrs.price_usd),
        change24h: decimal(attrs.price_change_percentage?.h24) ?? decimal(pool?.price_change_percentage?.h24),
        imageUrl: typeof attrs.image_url === 'string' ? attrs.image_url : null,
      });
    }
    return portfolioGaps(holdings, stake === null ? null : stake.positions.some(position => position.status !== 'inactive'), byMint);
  }

  async pnl(address: string) {
    const wallet = canonicalWallet(address);
    const balancesRes = await this.market.get('wallets/' + wallet + '/balances', {
      networks: 'solana',
    });
    if (!Array.isArray(balancesRes?.data?.attributes?.balances)) throw new BadGatewayException('Wallet balances unavailable');
    const rawBalances: { address?: string; symbol?: string; token_type?: string; value_usd?: unknown; image_url?: string }[] =
      balancesRes?.data?.attributes?.balances ?? [];

    const mintOf = (asset: (typeof rawBalances)[number]) =>
      asset.token_type === 'native'
        ? 'So11111111111111111111111111111111111111112'
        : (asset.address ?? '');

    const top12 = rawBalances
      .map((asset) => ({
        mint: mintOf(asset),
        symbol: (asset.symbol ?? '').trim(),
        imageUrl: asset.image_url ?? null,
        valueUsd: decimal(asset.value_usd) ?? 0,
      }))
      .filter((item) => item.mint.length >= 32 && item.valueUsd > 0)
      .sort((a, b) => b.valueUsd - a.valueUsd)
      .slice(0, 12);

    if (top12.length === 0) {
      return {
        emptyWallet: rawBalances.length === 0,
        noData: true,
        estimated: true,
        realizedUsd: null,
        unrealizedUsd: null,
        period: '24h',
        profitableRealizedTokens: 0,
        winCount: 0,
        lossCount: 0,
        hasStreakBonus: false,
        pnlSummaryText: '—',
        totalUsd: 0,
        slots: [],
      };
    }

    const uniqueMints = [...new Set(top12.map((t) => t.mint))];
    const multiRes = await this.market.get('networks/solana/tokens/multi/' + uniqueMints.join(','), {
      include: 'top_pools',
    });
    const includedPools = new Map<string, any>();
    for (const inc of multiRes?.included ?? []) {
      if (inc?.type === 'pool' && typeof inc?.id === 'string') {
        includedPools.set(inc.id, { ...inc.attributes, baseId: inc.relationships?.base_token?.data?.id });
      }
    }
    const h24ByMint = new Map<string, number>();
    const metaByMint = new Map<string, { symbol?: string; imageUrl?: string }>();
    for (const item of multiRes?.data ?? []) {
      const attrs = item?.attributes;
      const addr = attrs?.address;
      if (typeof addr === 'string') {
        metaByMint.set(addr, {
          symbol: typeof attrs?.symbol === 'string' ? attrs.symbol.trim() : undefined,
          imageUrl: typeof attrs?.image_url === 'string' ? attrs.image_url : undefined,
        });
      }
      let h24 = decimal(attrs?.price_change_percentage?.h24);
      if (h24 === null) {
        const poolId = item?.relationships?.top_pools?.data?.[0]?.id;
        if (typeof poolId === 'string') {
          const pool = includedPools.get(poolId);
          if (pool?.baseId === 'solana_' + addr) h24 = decimal(pool.price_change_percentage?.h24);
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
    const wins: { symbol: string; imageUrl: string | null }[] = [];
    const losses: { symbol: string; imageUrl: string | null }[] = [];

    for (const token of top12) {
      totalUsd += token.valueUsd;
      const h24 = h24ByMint.get(token.mint);
      if (h24 === undefined || h24 <= -100) continue;
      const meta = metaByMint.get(token.mint);
      const slot = {
        symbol: (token.symbol || meta?.symbol || token.mint.slice(0, 4)).toUpperCase(),
        imageUrl: meta?.imageUrl ?? token.imageUrl,
      };
      if (h24 >= 0) {
        winCount++;
        wins.push(slot);
      } else {
        lossCount++;
        losses.push(slot);
      }
      if (100 + h24 > 0) {
        change24hUsd += token.valueUsd * (h24 / (100 + h24));
      }
    }

    const activeCount = winCount + lossCount;
    const hasStreakBonus = winCount >= 8 || (activeCount > 0 && winCount / activeCount > 0.65);
    const roundedChange = Math.round(change24hUsd);
    const sign = roundedChange >= 0 ? '+' : '-';
    const pnlSummaryText = `≈${sign}$${Math.abs(roundedChange).toLocaleString('en-US')} (24h) · ${winCount} UP / ${lossCount} DOWN`;

    return {
      estimated: true,
      noData: !activeCount,
      partial: activeCount < top12.length,
      realizedUsd: null,
      unrealizedUsd: !activeCount ? null : Number(change24hUsd.toFixed(2)),
      period: '24h',
      profitableRealizedTokens: winCount,
      winCount,
      lossCount,
      hasStreakBonus,
      pnlSummaryText: activeCount ? pnlSummaryText : "—",
      totalUsd: Number(totalUsd.toFixed(2)),
      slots: [...wins, ...losses],
    };
  }

  async protection(address: string) {
    const wallet = canonicalWallet(address);
    const cachedEmpty = this.recentlyEmpty(wallet);
    const balancesRes = cachedEmpty ? null : await this.market.get('wallets/' + wallet + '/balances', {
      networks: 'solana',
    });
    const rawBalances: { address?: string; symbol?: string; token_type?: string; value_usd?: unknown; image_url?: string }[] =
      balancesRes?.data?.attributes?.balances ?? [];

    if (!cachedEmpty && !Array.isArray(balancesRes?.data?.attributes?.balances)) {
      throw new BadGatewayException('Wallet balances unavailable');
    }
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
      .filter((item) => item.mint.length >= 32 && item.valueUsd > 0)
      .sort((a, b) => b.valueUsd - a.valueUsd)
      .slice(0, 4);
    this.rememberBalances(wallet, balancesRes?.data?.attributes?.balances, top4.length);

    const infos = await Promise.all(
      top4.map((t) =>
        this.market.get('networks/solana/tokens/' + t.mint + '/info').catch(() => null),
      ),
    );

    const slots = top4.map((token, idx) => {
      const attrs = infos[idx]?.data?.attributes;
      const score = decimal(attrs?.gt_score);
      const gtScore = score !== null && score >= 0 && score <= 100 ? Math.round(score) : null;
      const mintAuth = attrs?.mint_authority;
      const freezeAuth = attrs?.freeze_authority;
      const top10Pct = topTen(attrs?.holders);
      const hasMintAuth = authority(mintAuth);
      const hasFreezeAuth = authority(freezeAuth);
      const isBroken =
        (gtScore !== null && gtScore < 40) ||
        hasMintAuth === true ||
        hasFreezeAuth === true ||
        (top10Pct !== null && top10Pct > 50);

      const ticker =
        (typeof attrs?.symbol === 'string' && attrs.symbol.trim()) ||
        token.symbol ||
        token.mint.slice(0, 4);

      return {
        ticker: ticker.toUpperCase(),
        gtScore,
        verified: [gtScore, hasMintAuth, hasFreezeAuth, top10Pct].every(x => x !== null),
        scoreText: gtScore !== null ? `GT ${Math.round(gtScore)}` : 'GT --',
        isBroken,
        hasMintAuth,
        hasFreezeAuth,
        top10Pct: top10Pct !== null ? Math.round(top10Pct) : null,
        imageUrl: (typeof attrs?.image_url === 'string' ? attrs.image_url : null) ?? token.imageUrl,
      };
    });

    const brokenCount = slots.filter((s) => s.isBroken).length;
    const headerTitle = slots.some(s => !s.verified) ? "PARTIAL DATA · " + brokenCount + " ALERTS" :
      brokenCount > 0
        ? `${slots.length}/4 auditados · ${brokenCount} ${brokenCount === 1 ? 'alerta' : 'alertas'}`
        : `${slots.length}/4 sin alertas`;

    return { emptyWallet: rawBalances.length === 0, noData: !slots.length, headerTitle: slots.length ? headerTitle : "NO ASSETS", slots };
  }

  async xray(address: string) {
    const wallet = canonicalWallet(address);
    const balancesRes = await this.market.get('wallets/' + wallet + '/balances', {
      networks: 'solana',
    });
    if (!Array.isArray(balancesRes?.data?.attributes?.balances)) throw new BadGatewayException('Wallet balances unavailable');
    const rawBalances: { address?: string; symbol?: string; value_usd?: unknown; image_url?: string }[] =
      balancesRes?.data?.attributes?.balances ?? [];

    const parsed = rawBalances.filter(asset => (decimal(asset.value_usd) ?? 0) > 0).map((asset) => ({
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
      emptyWallet: !rawBalances.length,
      noData: !parsed.length,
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

  async richInsights(address?: string, customMints?: string[], period?: '7d') {
    let baseTokens: { mint: string; symbol: string; valueUsd: number; imageUrl: string | null }[] = [];

    const requested = [...new Set(customMints ?? [])].filter(m => /^[1-9A-HJ-NP-Za-km-z]{32,44}$/.test(m)).slice(0, 15);
    const priced = new Set<string>();
    let walletTotal = 0;
    let emptyWallet = false;
    if (address) {
      const wallet = canonicalWallet(address);
      const cachedEmpty = !requested.length && this.recentlyEmpty(wallet);
      const balancesRes = cachedEmpty ? null : await this.market.get('wallets/' + wallet + '/balances', {
        networks: 'solana',
      });
      const rawBalances: { address?: string; symbol?: string; token_type?: string; value_usd?: unknown; image_url?: string }[] =
        balancesRes?.data?.attributes?.balances ?? [];
      if (!cachedEmpty && !Array.isArray(balancesRes?.data?.attributes?.balances)) {
        throw new BadGatewayException('Wallet balances unavailable');
      }
      const mintOf = (asset: (typeof rawBalances)[number]) =>
        asset.token_type === 'native'
          ? 'So11111111111111111111111111111111111111112'
          : (asset.address ?? '');
      emptyWallet = rawBalances.length === 0;
      for (const asset of rawBalances) {
        const value = decimal(asset.value_usd);
        if (value !== null && value > 0) {
          priced.add(mintOf(asset));
          walletTotal += value;
        }
      }
      baseTokens = rawBalances
        .map((asset) => ({
          mint: mintOf(asset),
          symbol: (asset.symbol ?? '').trim(),
          valueUsd: decimal(asset.value_usd) ?? 0,
          imageUrl: asset.image_url ?? null,
        }))
        .filter(item => requested.length ? requested.includes(item.mint) : item.mint.length >= 32 && item.valueUsd > 0)
        .sort((a, b) => b.valueUsd - a.valueUsd)
        .slice(0, 15);
      if (!requested.length) this.rememberBalances(wallet, balancesRes?.data?.attributes?.balances, baseTokens.length);
    }

    if (requested.length) {
      const holdings = new Map(baseTokens.map(token => [token.mint, token]));
      baseTokens = requested.map(mint => holdings.get(mint) ?? { mint, symbol: '', valueUsd: 0, imageUrl: null });
    }
    if (baseTokens.length === 0) {
      return {
        emptyWallet, noData: !emptyWallet,
        totalUsd: 0,
        dna: {
          headerTitle: 'NO ASSETS',
          gainerText: '—',
          loserText: '—',
          gainerLogo: null,
          loserLogo: null,
          walletState: 0,
        },
        items: [],
      };
    }

    const uniqueMints = [...new Set(baseTokens.map((t) => t.mint))];
    const [multiRes, ...infoList] = await Promise.all([
      this.market.get('networks/solana/tokens/multi/' + uniqueMints.join(','), { include: 'top_pools' }).catch(() => null),
      ...uniqueMints.slice(0, 12).map((mint) => this.cachedTokenInfo(mint)),
    ]);

    const poolById = new Map<string, any>();
    for (const inc of multiRes?.included ?? []) {
      if (inc?.type === 'pool' && typeof inc?.id === 'string') {
        poolById.set(inc.id, { ...inc.attributes, baseId: inc.relationships?.base_token?.data?.id });
      }
    }
    const tokenAttrsByMint = new Map<string, any>();
    const topPoolByMint = new Map<string, any>();
    for (const item of multiRes?.data ?? []) {
      const attrs = item?.attributes;
      const addr = attrs?.address;
      if (typeof addr !== 'string') continue;
      tokenAttrsByMint.set(addr, attrs);
      const poolId = item?.relationships?.top_pools?.data?.[0]?.id;
      if (typeof poolId === 'string' && poolById.has(poolId)) {
        topPoolByMint.set(addr, poolById.get(poolId));
      }
    }
    const infoByMint = new Map<string, any>();
    uniqueMints.slice(0, 12).forEach((mint, idx) => {
      if (infoList[idx]) infoByMint.set(mint, infoList[idx]);
    });

    const weeklyByCoinId = new Map<string, number>();
    if (period === '7d') {
      const coinIds = [...new Set(uniqueMints.flatMap((mint) => {
        const id = tokenAttrsByMint.get(mint)?.coingecko_coin_id ?? infoByMint.get(mint)?.coingecko_coin_id;
        return typeof id === 'string' && id ? [id] : [];
      }))].sort();
      if (coinIds.length) {
        const markets = await this.market.getV3('coins/markets', {
          vs_currency: 'usd',
          ids: coinIds.join(','),
          price_change_percentage: '7d',
        }).catch(() => null);
        if (Array.isArray(markets)) {
          for (const coin of markets) {
            const change = decimal(coin?.price_change_percentage_7d_in_currency);
            if (typeof coin?.id === 'string' && change !== null && change > -100) weeklyByCoinId.set(coin.id, change);
          }
        }
      }
    }

    const totalUsd = walletTotal;
    const items = baseTokens.map((t) => {
      const tAttrs = tokenAttrsByMint.get(t.mint);
      const poolAttrs = topPoolByMint.get(t.mint);
      const iAttrs = infoByMint.get(t.mint);
      const symbol = (t.symbol || tAttrs?.symbol || iAttrs?.symbol || t.mint.slice(0, 4)).trim();
      const imageUrl = (typeof tAttrs?.image_url === 'string' ? tAttrs.image_url : null)
        ?? (typeof iAttrs?.image_url === 'string' ? iAttrs.image_url : null)
        ?? t.imageUrl;
      const h24 = decimal(tAttrs?.price_change_percentage?.h24) ?? (poolAttrs?.baseId === 'solana_' + t.mint ? decimal(poolAttrs?.price_change_percentage?.h24) : null);
      const reserveUsd = decimal(poolAttrs?.reserve_in_usd);
      const volume24hUsd = decimal(poolAttrs?.volume_usd?.h24) ?? decimal(tAttrs?.volume_usd?.h24);
      const mcapUsd = decimal(tAttrs?.market_cap_usd);
      const gtScore = decimal(iAttrs?.gt_score);
      const top10Pct = topTen(iAttrs?.holders);
      const hasMintAuth = authority(iAttrs?.mint_authority) === true;
      const hasFreezeAuth = authority(iAttrs?.freeze_authority) === true;
      const isBroken = (gtScore !== null && gtScore < 40) || hasMintAuth || hasFreezeAuth || (top10Pct !== null && top10Pct > 50);
      const weightPct = totalUsd > 0 ? (100 * t.valueUsd) / totalUsd : 0;
      const liqHealth = liquidityScore(reserveUsd, mcapUsd);
      const category = requested.length && !tAttrs?.coingecko_coin_id && !iAttrs?.coingecko_coin_id ? 'UNKNOWN' : classifyDnaCategory(symbol);
      return {
        mint: t.mint,
        hasPosition: priced.has(t.mint),
        hasData: Boolean(tAttrs || iAttrs || poolAttrs || priced.has(t.mint)),
        priceUsd: decimal(tAttrs?.price_usd),
        symbol,
        imageUrl,
        valueUsd: t.valueUsd,
        weightPct: Number(weightPct.toFixed(1)),
        h24: h24 === null || h24 < -100 ? null : Number(h24.toFixed(2)),
        ...(period === '7d' ? { d7: weeklyByCoinId.get(tAttrs?.coingecko_coin_id ?? iAttrs?.coingecko_coin_id) ?? null } : {}),
        gtScore: gtScore !== null ? Math.round(gtScore) : null,
        isBroken,
        top10Pct: top10Pct !== null ? Math.round(top10Pct) : null,
        liquidityUsd: reserveUsd !== null ? Math.round(reserveUsd) : null,
        volume24hUsd: volume24hUsd !== null ? Math.round(volume24hUsd) : null,
        liquidityHealth: liqHealth,
        category,
      };
    });

    const sortedByH24 = items.filter((item): item is typeof item & { h24: number } => item.h24 !== null).sort((a, b) => b.h24 - a.h24);
    const best = sortedByH24[0];
    const worst = sortedByH24[sortedByH24.length - 1];
    const totalsByCat: Record<string, number> = { RWA: 0, STABLE: 0, MAJOR: 0, MEME: 0, UNKNOWN: 0 };
    for (const item of items) totalsByCat[item.category] += item.valueUsd;
    const rankedCats = Object.entries(totalsByCat)
      .filter(([, val]) => val > 0)
      .sort((a, b) => b[1] - a[1])
      .slice(0, 2)
      .map(([cat, val]) => `${Math.round((100 * val) / totalUsd)}% ${cat}`);
    const coverage = sortedByH24.reduce((sum, item) => sum + item.weightPct, 0);
    const avgH24 = coverage ? sortedByH24.reduce((s, item) => s + item.h24 * item.weightPct, 0) / coverage : 0;
    const walletState = avgH24 >= 2 ? 0 : avgH24 <= -5 ? 2 : 1;

    return {
      totalUsd,
      noData: !items.some(item => item.hasData),
      dna: {
        headerTitle: rankedCats.join(' · ') || '—',
        gainerText: best ? `${best.symbol} ${best.h24 >= 0 ? '+' : ''}${best.h24.toFixed(1)}%` : '—',
        loserText: worst ? `${worst.symbol} ${worst.h24 >= 0 ? '+' : ''}${worst.h24.toFixed(1)}%` : '—',
        gainerLogo: best?.imageUrl ?? null,
        loserLogo: worst?.imageUrl ?? null,
        walletState,
      },
      items,
    };
  }

  async pnlDays(address: string) {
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

    if (!Array.isArray(balancesRes?.data?.attributes?.balances)) throw new BadGatewayException('Wallet balances unavailable');
    const topTokens = rawBalances
      .map((asset) => ({
        mint: mintOf(asset),
        symbol: (asset.symbol ?? '').trim(),
        imageUrl: asset.image_url ?? null,
        valueUsd: decimal(asset.value_usd) ?? 0,
      }))
      .filter((item) => item.mint.length >= 32 && item.valueUsd > 0)
      .sort((a, b) => b.valueUsd - a.valueUsd)
      .slice(0, 8);

    const dayMs = 86_400_000;
    const todayEpochDay = Math.floor(Date.now() / dayMs);
    const epochDays = Array.from({ length: 15 }, (_, i) => todayEpochDay - (14 - i));

    const nonStables = topTokens.filter((t) => classifyDnaCategory(t.symbol) !== 'STABLE').slice(0, 5);
    const multiRes = nonStables.length
      ? await this.market.get('networks/solana/tokens/multi/' + nonStables.map((t) => t.mint).join(','), {
          include: 'top_pools',
        }).catch(() => null)
      : null;

    const poolIdByMint = new Map<string, string>();
    const metaByMint = new Map<string, { symbol?: string; imageUrl?: string }>();
    for (const item of multiRes?.data ?? []) {
      const addr = item?.attributes?.address;
      if (typeof addr !== 'string') continue;
      metaByMint.set(addr, {
        symbol: typeof item?.attributes?.symbol === 'string' ? item.attributes.symbol.trim() : undefined,
        imageUrl: typeof item?.attributes?.image_url === 'string' ? item.attributes.image_url : undefined,
      });
      const rawPoolId = item?.relationships?.top_pools?.data?.[0]?.id;
      if (typeof rawPoolId === 'string') {
        poolIdByMint.set(addr, rawPoolId.replace(/^solana_/, ''));
      }
    }

    const ohlcvResults = await Promise.all(
      nonStables.map(async (token) => {
        const poolAddr = poolIdByMint.get(token.mint);
        if (!poolAddr) return { token, candles: [] as number[][] };
        const res = await this.market
          .get('networks/solana/pools/' + poolAddr + '/ohlcv/day', { limit: '16', token: token.mint, currency: 'usd' })
          .catch(() => null);
        const list = Array.isArray(res?.data?.attributes?.ohlcv_list) ? res.data.attributes.ohlcv_list : [];
        return { token, candles: list as number[][] };
      }),
    );

    const dailyPnl = new Array<number>(15).fill(0);
    const measured = new Array<number>(15).fill(0);
    let moverSymbol: string | null = null;
    let moverLogo: string | null = null;
    let moverPnlUsd = 0;
    let moverAbsPnl = 0;
    let moverDayIndex = 0;

    for (const { token, candles } of ohlcvResults) {
      if (candles.length < 2) continue;
      const closeByDay = new Map<number, number>();
      for (const c of candles) {
        if (!Array.isArray(c) || c.length < 5) continue;
        const ed = Math.floor(Number(c[0]) / 86400);
        const close = Number(c[4]);
        if (Number.isFinite(ed) && Number.isFinite(close) && close > 0) {
          closeByDay.set(ed, close);
        }
      }
      const lastClose = closeByDay.get(Math.max(...closeByDay.keys()));
      if (!lastClose) continue;
      // Estimate price movement at constant holdings, not realized trading gains.
      const units = token.valueUsd / lastClose;
      const meta = metaByMint.get(token.mint);
      const sym = (token.symbol || meta?.symbol || token.mint.slice(0, 4)).toUpperCase();
      const logo = meta?.imageUrl ?? token.imageUrl ?? null;

      for (let i = 0; i < epochDays.length; i++) {
        const ed = epochDays[i];
        const closeToday = closeByDay.get(ed);
        const closePrev = closeByDay.get(ed - 1);
        if (!closeToday || !closePrev || closePrev <= 0) continue;
        const pnl = units * (closeToday - closePrev);
        if (!Number.isFinite(pnl)) continue;
        measured[i]++;
        dailyPnl[i] += pnl;
        if (Math.abs(pnl) > moverAbsPnl) {
          moverAbsPnl = Math.abs(pnl);
          moverSymbol = sym;
          moverLogo = logo;
          moverPnlUsd = pnl;
          moverDayIndex = i + 1;
        }
      }
    }

    const coveredDays = measured.filter(n => n > 0).length;
    const complete = nonStables.length > 0 && measured.every(n => n === nonStables.length);
    const netPnlUsd = dailyPnl.reduce((s, v) => s + v, 0);
    let winCount = 0;
    let lossCount = 0;
    let bestDayIndex = 0;
    let worstDayIndex = 0;
    let bestVal = -Infinity;
    let worstVal = Infinity;
    let maxAbs = 1;
    for (let i = 0; i < 15; i++) {
      if (!measured[i]) continue;
      const v = dailyPnl[i];
      if (v > 0.01) winCount++;
      else if (v < -0.01) lossCount++;
      if (v > bestVal) {
        bestVal = v;
        bestDayIndex = i + 1;
      }
      if (v < worstVal) {
        worstVal = v;
        worstDayIndex = i + 1;
      }
      if (Math.abs(v) > maxAbs) maxAbs = Math.abs(v);
    }

    let streak = 0;
    const lastSign = dailyPnl[14] >= 0 ? 1 : -1;
    for (let i = 14; i >= 0; i--) {
      if (!measured[i]) break;
      if (lastSign > 0 && dailyPnl[i] > 0.01) streak++;
      else if (lastSign < 0 && dailyPnl[i] < -0.01) streak--;
      else break;
    }

    const days = epochDays.map((ed, i) => {
      const d = new Date(ed * dayMs);
      const label = `${String(d.getUTCMonth() + 1).padStart(2, '0')}/${String(d.getUTCDate()).padStart(2, '0')}`;
      const pnlUsd = Number(dailyPnl[i].toFixed(2));
      const value = Math.max(-100, Math.min(100, Math.round((dailyPnl[i] / maxAbs) * 100)));
      return { label, pnlUsd: measured[i] ? pnlUsd : null, value: measured[i] ? value : null,
        measured: measured[i], partial: measured[i] > 0 && measured[i] < nonStables.length };
    });

    return {
      emptyWallet: rawBalances.length === 0,
      periodDays: 15,
      coveredDays, complete, estimated: true,
      netPnlUsd: coveredDays ? Number(netPnlUsd.toFixed(2)) : null,
      winCount,
      lossCount,
      streak,
      bestDayIndex,
      worstDayIndex,
      moverSymbol,
      moverPnlUsd: moverSymbol ? Number(moverPnlUsd.toFixed(2)) : null,
      moverLogo,
      moverDayIndex,
      days,
    };
  }
}
