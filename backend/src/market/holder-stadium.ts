const dayMs = 86_400_000;
const distributionKeys = ['top_10', '11_20', '21_40', 'rest'] as const;

function nonnegative(value: unknown): number | null {
  if (typeof value !== 'number' && (typeof value !== 'string' || !value.trim())) return null;
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : null;
}

export function holderStadium(
  mint: string,
  history: unknown,
  metadata: { symbol?: string; name?: string; image_url?: string;
    holders?: { count?: unknown; distribution_percentage?: Partial<Record<(typeof distributionKeys)[number], unknown>> } } | null,
  now = Date.now(),
) {
  const today = Math.floor(now / dayMs);
  const snapshots = new Map<number, { time: number; count: number }>();
  if (Array.isArray(history)) {
    for (const row of history) {
      if (!Array.isArray(row) || typeof row[0] !== 'string') continue;
      const time = Date.parse(row[0]);
      const count = nonnegative(row[1]);
      if (!Number.isFinite(time) || time > now || count === null || !Number.isSafeInteger(count)) continue;
      const day = Math.floor(time / dayMs);
      if ((snapshots.get(day)?.time ?? -Infinity) <= time) snapshots.set(day, { time, count });
    }
  }
  const latest = Math.max(...snapshots.keys());
  const fresh = latest >= today - 1;
  const current = fresh ? snapshots.get(latest)?.count : undefined;
  const baseline = fresh ? snapshots.get(latest - 7)?.count : undefined;
  const trend = current !== undefined && baseline !== undefined && baseline > 0
    ? 100 * (current - baseline) / baseline : null;
  const counts = Array.from({ length: 7 }, (_, i) => {
    const end = fresh ? latest - 6 + i : today - 6 + i;
    const a = snapshots.get(end - 1)?.count;
    const b = snapshots.get(end)?.count;
    return { end, delta: fresh && a !== undefined && b !== undefined ? b - a : null };
  });
  const maxDelta = Math.max(1, ...counts.map(({ delta }) => Math.abs(delta ?? 0)));
  const peak = Math.max(0, ...counts.map(({ delta }) => delta ?? 0));
  const worst = Math.min(0, ...counts.map(({ delta }) => delta ?? 0));
  const distribution = distributionKeys.map(key => nonnegative(metadata?.holders?.distribution_percentage?.[key]));
  const sum = distribution.reduce<number>((total, value) => total + (value ?? 0), 0);
  const completeDistribution = distribution.every(value => value !== null && value <= 100) && Math.abs(sum - 100) <= 1;
  const top10 = distribution[0] !== null && distribution[0] <= 100 ? distribution[0] : null;
  const overallState = trend === null ? 1 : trend > 5 ? 0 : trend >= -2 ? 1 : trend >= -10 ? 2 : 3;
  const latestDelta = counts[6].delta;
  const numericCount = nonnegative(metadata?.holders?.count) ?? current;
  const format = new Intl.NumberFormat('en-US');
  const signed = (value: number, digits: number) => (value > 0 ? '+' : '') + value.toFixed(digits);
  const tokenSymbol = metadata?.symbol?.trim().slice(0, 16).toUpperCase() || mint.slice(0, 6);
  return {
    imageUrl: metadata?.image_url ?? null,
    hasData: trend !== null,
    strings: {
      headerTitle: 'HOLDERS · ' + tokenSymbol,
      tokenSymbol,
      tokenName: metadata?.name ?? tokenSymbol,
      holdersText: numericCount === undefined ? '—' : format.format(numericCount),
      holdersDeltaText: trend === null ? '— 7D' : signed(trend, 1) + '% 7D',
      newHoldersText: latestDelta === null ? '' : (latestDelta > 0 ? '+' : '') + format.format(latestDelta) + (latest === today ? ' TODAY' : ' LAST DAY'),
      verdictText: trend === null ? 'TREND UNAVAILABLE' : ['CROWD GROWING', 'CROWD STABLE', 'HOLDERS LEAVING', 'SHARP DECLINE'][overallState],
      concentrationText: top10 === null ? 'TOP 10 · —' : 'TOP 10 · ' + top10.toFixed(1) + '%',
      dataNoteText: trend === null ? '7D HISTORY UNAVAILABLE' : '',
      ...Object.fromEntries(counts.map(({ end, delta }, i) => [
        'day' + (i + 1) + 'Label', delta === null ? '—' : new Date(end * dayMs).toISOString().slice(8, 10),
      ])),
    },
    numbers: {
      overallState,
      concentrationState: top10 === null ? 0 : top10 > 45 ? 2 : top10 >= 20 ? 1 : 0,
      trendValue: Math.max(-100, Math.min(100, (trend ?? 0) * 10)),
      peakDayIndex: peak > 0 ? counts.findIndex(day => day.delta === peak) + 1 : 0,
      worstDayIndex: worst < 0 ? counts.findIndex(day => day.delta === worst) + 1 : 0,
      ...Object.fromEntries(distribution.map((value, i) => [
        'dist' + (i + 1) + 'Pct', completeDistribution ? (value ?? 0) * 100 / sum : i === 0 ? top10 ?? 0 : 0,
      ])),
      ...Object.fromEntries(counts.map(({ delta }, i) => ['day' + (i + 1) + 'Value', 100 * (delta ?? 0) / maxDelta])),
    },
  };
}
