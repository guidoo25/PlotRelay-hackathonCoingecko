export const gapCandidates = [
  { symbol: 'USDC', role: 'USD RESERVE', mint: 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v' },
  { symbol: 'NVDAx', role: 'RWA EXPOSURE', mint: 'Xsc9qvGR1efVDFGLrVsmkzv3qi45LTBjeUKSPmx9qEh' },
  { symbol: 'JitoSOL', role: 'LIQUID STAKING', mint: 'J1toso1uCk3RLmjorhTtrVwY9HJ7X8V9yYac6Y7kGCPn' },
  { symbol: 'JUP', role: 'SOLANA MAJOR', mint: 'JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN' },
] as const;

export type GapHolding = { mint: string; symbol: string; usd: number; category: 'STABLE' | 'RWA' | 'MAJOR' | 'MEME' };
export type CandidateQuote = { price: number | null; change24h: number | null; imageUrl: string | null };

export function portfolioGaps(
  holdings: GapHolding[],
  hasNativeStake: boolean | null,
  quotes: ReadonlyMap<string, CandidateQuote>,
) {
  const totalUsd = holdings.reduce((sum, asset) => sum + asset.usd, 0);
  const allocation = (category: GapHolding['category']) => totalUsd > 0
    ? 100 * holdings.filter(asset => asset.category === category).reduce((sum, asset) => sum + asset.usd, 0) / totalUsd
    : 0;
  const stables = allocation('STABLE');
  const rwa = allocation('RWA');
  const memes = allocation('MEME');
  const hasLiquidStake = holdings.some(asset => ['JITOSOL', 'MSOL', 'BSOL', 'INF'].includes(asset.symbol.toUpperCase()));
  const flags = [
    totalUsd > 20 && stables < 5,
    totalUsd > 0 && rwa === 0,
    totalUsd > 0 && !hasLiquidStake && hasNativeStake === false,
    memes >= 35,
  ];
  const gaps = ['low_stable_reserve', 'no_rwa', 'no_yield', 'memecoin_heavy'].filter((_, index) => flags[index]);
  const pct = (value: number) => value > 0 && value < 1 ? '<1%' : Math.round(value) + '%';
  const alerts = [flags[0] ? pct(stables) + ' STABLES' : '', flags[1] ? '0% RWA' : '',
    flags[2] ? 'NO STAKING DETECTED' : '', flags[3] ? pct(memes) + ' MEMES' : ''].filter(Boolean);
  const slots = totalUsd <= 0 ? [] : gapCandidates.map((candidate, index) => {
    const quote = quotes.get(candidate.mint);
    const price = quote?.price;
    const change = quote?.change24h;
    const held = holdings.some(asset => asset.mint === candidate.mint);
    const metricText = index === 1 && change != null
      ? (change > 0 ? '+' : '') + change.toFixed(1) + '% 24H'
      : price != null ? 'USD ' + price.toFixed(index === 0 ? 3 : 2) : 'QUOTE UNAVAILABLE';
    return {
      ...candidate,
      metricText,
      imageUrl: quote?.imageUrl ?? null,
      actionText: held ? 'REVIEW HOLDING' : 'EXPLORE TOKEN',
      state: flags[index] ? (index < 2 ? 0 : 1) : 2,
      order: index,
    };
  }).sort((a, b) => a.state - b.state || a.order - b.order);
  return {
    headerTitle: 'PORTFOLIO GAP BUILDER',
    gapAlertText: totalUsd <= 0 ? 'NO PRICED HOLDINGS' : alerts.join(' · ') || 'NO FLAGGED GAPS',
    gaps,
    slots,
  };
}
