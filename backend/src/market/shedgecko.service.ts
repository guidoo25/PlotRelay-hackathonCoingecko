import { Injectable } from '@nestjs/common';

type ColData<T = any> = {
  c?: string;
  e?: string[];
  i?: number[];
  d: T[];
};

type ShedSnapshot = {
  generated_at?: string;
  window_days?: number;
  rule_check?: {
    scene?: number;
    still_trading?: Record<string, number>;
    trading_liquidity_unknown?: Record<string, number>;
    judged_week?: Record<string, number>;
    lasted_week?: Record<string, number>;
    day_mark?: {
      rt?: {
        by_launchpad?: Record<string, { judged?: number; lasted?: number }>;
      };
      by_launchpad?: Record<string, { judged?: number; lasted?: number }>;
    };
    week_mark?: {
      by_launchpad?: Record<string, { judged?: number; lasted?: number }>;
    };
    month_mark?: {
      by_launchpad?: Record<string, { judged?: number; lasted?: number }>;
    };
  };
  tokens?: {
    cols?: Record<string, ColData>;
  };
};

const SNAPSHOT_URL = 'https://shedgecko.app/data/snapshot.json';
const CACHE_TTL_MS = 5 * 60 * 1000;
const MONTH_NAMES = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];

const LAUNCHPAD_ROWS: { key: string; name: string }[] = [
  { key: 'pump-fun', name: 'Pump.fun' },
  { key: 'letsbonk-fun', name: 'Bonk.fun' },
  { key: 'meteora-dbc', name: 'Meteora DBC' },
  { key: 'raydium-launchlab', name: 'LaunchLab' },
  { key: 'stonkfun', name: 'StonkFun' },
];

const COMPACT_USD = new Intl.NumberFormat('en-US', {
  style: 'currency',
  currency: 'USD',
  notation: 'compact',
  maximumFractionDigits: 1,
});

function formatSnapshotDate(iso?: string): string {
  const ts = iso ? Date.parse(iso) : NaN;
  const date = Number.isFinite(ts) ? new Date(ts) : new Date();
  const dd = String(date.getUTCDate()).padStart(2, '0');
  const mon = MONTH_NAMES[date.getUTCMonth()] ?? 'UTC';
  const hh = String(date.getUTCHours()).padStart(2, '0');
  const mm = String(date.getUTCMinutes()).padStart(2, '0');
  return `${dd} ${mon} · ${hh}:${mm} UTC`;
}

function formatRatio(lasted?: number, judged?: number): string {
  if (!judged || judged <= 0) return '—';
  const safeLasted = Math.max(0, lasted ?? 0);
  return `${safeLasted.toLocaleString('en-US')} / ${judged.toLocaleString('en-US')}`;
}

function formatUsdCompact(value: number | null): string {
  if (value === null || !Number.isFinite(value)) return '—';
  if (value < 1000) return `$${Math.round(value)}`;
  return COMPACT_USD.format(value);
}

function getColumnValue<T = any>(col: ColData<T> | undefined, rowIndex: number): T | null {
  if (!col) return null;
  if (Array.isArray(col.i)) {
    const pos = col.i.indexOf(rowIndex);
    if (pos === -1) return null;
    const val = col.d[pos];
    return val === undefined ? null : val;
  }
  const raw = col.d[rowIndex];
  if (raw === undefined || raw === null) return null;
  if (col.c === 'enum' && Array.isArray(col.e) && typeof raw === 'number') {
    return (col.e[raw] as unknown as T) ?? null;
  }
  return raw;
}

@Injectable()
export class ShedGeckoService {
  private cached: { expiresAt: number; data: ShedSnapshot } | null = null;
  private inFlight: Promise<ShedSnapshot> | null = null;

  private async fetchSnapshot(): Promise<ShedSnapshot> {
    if (this.cached && this.cached.expiresAt > Date.now()) {
      return this.cached.data;
    }
    if (this.inFlight) return this.inFlight;
    this.inFlight = (async () => {
      try {
        const res = await fetch(SNAPSHOT_URL, {
          headers: { Accept: 'application/json' },
          signal: AbortSignal.timeout(12_000),
        });
        if (!res.ok) throw new Error(`ShedGecko HTTP ${res.status}`);
        const data = (await res.json()) as ShedSnapshot;
        this.cached = { expiresAt: Date.now() + CACHE_TTL_MS, data };
        return data;
      } catch (err) {
        if (this.cached?.data) return this.cached.data;
        throw err;
      } finally {
        this.inFlight = null;
      }
    })();
    return this.inFlight;
  }

  async getLaunchyard() {
    const snap = await this.fetchSnapshot();
    const rc = snap.rule_check ?? {};
    const total = Number(rc.scene ?? snap.tokens?.cols?.s?.d?.length ?? 0);
    const stillTrading = Number(rc.still_trading?.all ?? 0);
    const fading = Number(rc.trading_liquidity_unknown?.all ?? 0);
    const dropCol = snap.tokens?.cols?.D;
    const droppedCount = Array.isArray(dropCol?.d)
      ? dropCol.d.filter((v) => v !== null && v !== undefined).length
      : Math.max(0, total - stillTrading - fading);
    const tooYoung = Math.max(0, total - stillTrading - fading - droppedCount);

    const dayByLp = rc.day_mark?.rt?.by_launchpad ?? rc.day_mark?.by_launchpad ?? {};
    const weekByLp = rc.week_mark?.by_launchpad ?? {};
    const monthByLp = rc.month_mark?.by_launchpad ?? {};

    return {
      headerTitle: 'Launchyard',
      cohortText: `${total.toLocaleString('en-US')} tracked`,
      updatedText: formatSnapshotDate(snap.generated_at),
      weekText: formatRatio(rc.lasted_week?.all, rc.judged_week?.all),
      lanes: [
        tooYoung.toLocaleString('en-US'),
        stillTrading.toLocaleString('en-US'),
        fading.toLocaleString('en-US'),
        droppedCount.toLocaleString('en-US'),
      ],
      pads: LAUNCHPAD_ROWS.map((pad) => ({
        name: pad.name,
        dayText: formatRatio(dayByLp[pad.key]?.lasted, dayByLp[pad.key]?.judged),
        weekText: formatRatio(weekByLp[pad.key]?.lasted, weekByLp[pad.key]?.judged),
        monthText: formatRatio(monthByLp[pad.key]?.lasted, monthByLp[pad.key]?.judged),
      })),
    };
  }

  async getDepartureBoard() {
    const snap = await this.fetchSnapshot();
    const cols = snap.tokens?.cols ?? {};
    const syms = cols.s?.d ?? [];
    const total = syms.length;
    const windowDays = Number(snap.window_days ?? 13);

    type RowCandidate = {
      index: number;
      symbol: string;
      mint: string;
      reserveUsd: number;
      volume24hUsd: number;
      holderTop10Pct: number | null;
      alive: boolean;
      cancelDay: number;
      score: number;
    };

    const aliveRows: RowCandidate[] = [];
    const droppedRows: RowCandidate[] = [];

    for (let i = 0; i < total; i++) {
      const sym = String(getColumnValue(cols.s, i) ?? '').trim();
      const mint = String(getColumnValue(cols.m, i) ?? '').trim();
      if (!sym || !mint) continue;

      const dRaw = getColumnValue<number>(cols.D, i);
      const lRaw = Number(getColumnValue<number>(cols.L, i) ?? 0);
      const reserveUsd = Number(getColumnValue<number>(cols.r, i) ?? 0);
      const volume24hUsd = Number(getColumnValue<number>(cols.v24, i) ?? 0);
      const wInfo = getColumnValue<{ gt?: number }>(cols.w, i);
      const holderTop10Pct = typeof wInfo?.gt === 'number' ? wInfo.gt : null;

      if (dRaw === null || dRaw === undefined) {
        aliveRows.push({
          index: i,
          symbol: sym.slice(0, 10),
          mint,
          reserveUsd,
          volume24hUsd,
          holderTop10Pct,
          alive: true,
          cancelDay: 8,
          score: volume24hUsd * 2 + reserveUsd,
        });
      } else {
        const lifetimeDays = Number(dRaw) / 10_000;
        const dropOffsetDays = lRaw / 24 + lifetimeDays;
        const daysAgoDropped = Math.max(0, windowDays - dropOffsetDays);
        if (daysAgoDropped <= 7.0 && (reserveUsd >= 1000 || volume24hUsd >= 100)) {
          const cancelDay = Math.max(0.15, Math.min(6.95, Number((7 - daysAgoDropped).toFixed(3))));
          droppedRows.push({
            index: i,
            symbol: sym.slice(0, 10),
            mint,
            reserveUsd,
            volume24hUsd,
            holderTop10Pct,
            alive: false,
            cancelDay,
            score: volume24hUsd + reserveUsd + lifetimeDays * 1500,
          });
        }
      }
    }

    aliveRows.sort((a, b) => b.score - a.score);
    droppedRows.sort((a, b) => b.score - a.score);

    const selected: RowCandidate[] = [
      ...aliveRows.slice(0, 2),
      ...droppedRows.slice(0, 6 - Math.min(2, aliveRows.length)),
    ].slice(0, 6);

    const slots = selected.map((row) => {
      const highConc = row.holderTop10Pct !== null && row.holderTop10Pct > 55;
      const thinPool = row.reserveUsd < 5000;
      const delayed = highConc || thinPool || !row.alive;
      let statusText = 'AIRBORNE';
      let warningText = '';
      if (delayed && row.alive) {
        statusText = 'DELAYED';
        warningText = highConc ? 'TOP 10 >55%' : 'THIN POOL';
      } else if (!row.alive) {
        statusText = 'DELAYED';
        warningText = thinPool ? 'THIN POOL' : 'FADING LIQ';
      }

      return {
        symbol: row.symbol,
        mint: row.mint,
        statusText,
        warningText,
        poolText: formatUsdCompact(row.reserveUsd),
        volumeText: formatUsdCompact(row.volume24hUsd),
        spreadText: '—',
        alert: delayed ? 1 : 0,
        cancelDay: row.cancelDay,
      };
    });

    return {
      headerTitle: 'DEPARTURES',
      sourceText: 'COINGECKO DATA',
      sourceTimeText: formatSnapshotDate(snap.generated_at),
      timelineDay: 0,
      slots,
    };
  }
}
