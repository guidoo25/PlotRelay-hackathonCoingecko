import type { CoinGeckoClient } from './coingecko.client';
import { rankRadarPools, verifiedRadarTarget } from './buy-radar';

const SOL = 'So11111111111111111111111111111111111111112';
const DAY = 86400;
const usd = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD', maximumSignificantDigits: 5 });
const percent = new Intl.NumberFormat('en-US', {style:'percent', maximumFractionDigits:1, signDisplay:'exceptZero'});
const positive = (n: unknown) => Number.isFinite(Number(n)) && Number(n)>0 ? Number(n) : null;
const mintPattern = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;

async function history(client: CoinGeckoClient, mint: string, today: number) {
  const data = await client.get('networks/solana/tokens/' + mint + '/ohlcv/day', {
    currency:'usd', aggregate:'1', limit:'30', before_timestamp:String(today),
  }).catch(() => null);
  const candles = new Map<number, {open:number; high:number}>();
  const rows = data?.data?.attributes?.ohlcv_list;
  for (const row of Array.isArray(rows) ? rows : []) {
    if (!Array.isArray(row)) continue;
    const day = (today - Number(row[0])) / DAY;
    const open = positive(row[1]), high = positive(row[2]);
    if (Number.isInteger(day) && day >= 1 && day <= 30 && open && high && high >= open)
      candles.set(day,{open,high});
  }
  return candles;
}

async function quotes(client: CoinGeckoClient, ids: string[]) {
  const result = new Map<string,{symbol:string;price:number|null}>();
  if (!ids.length) return result;
  const response = await client.get('networks/solana/tokens/multi/' + ids.join(',')).catch(() => null);
  for (const row of Array.isArray(response?.data) ? response.data : []) {
    const a = row?.attributes;
    if (ids.includes(a?.address)) result.set(a.address,{
      symbol:String(a.symbol || a.address.slice(0,6)).slice(0,10), price:positive(a.price_usd),
    });
  }
  return result;
}

export async function whatIf(client: CoinGeckoClient, mint = SOL) {
  const today = Math.floor(Date.now()/1000/DAY)*DAY;
  const [prices,days] = await Promise.all([quotes(client,[mint]),history(client,mint,today)]);
  const asset = prices.get(mint);
  const strings: Record<string,string> = {
    title:(asset?.symbol || mint.slice(0,6)) + ' · $100 SIM',
    spot:asset?.price ? 'NOW ' + usd.format(asset.price) : 'NO DATA',
  };
  const colors: Record<string,number> = {};
  [1,7,30].forEach((day,i) => {
    const entry = days.get(day)?.open;
    const value = entry && asset?.price ? 100*asset.price/entry : NaN;
    const n = i+1;
    strings['value'+n] = Number.isFinite(value) ? usd.format(value) : '—';
    strings['change'+n] = Number.isFinite(value) ? percent.format(value/100-1) : '—';
    colors['tint'+n] = !Number.isFinite(value) || value === 100 ? 0xffc9d4da : value > 100 ? 0xff77edca : 0xffff916d;
  });
  return {strings,colors};
}

async function dips(client: CoinGeckoClient, selected: string[]) {
  const auto = !selected.length;
  let ids = selected;
  if (auto) {
    const data = await client.get('networks/solana/trending_pools',{page:'1'}).catch(()=>null);
    const pools = rankRadarPools(Array.isArray(data?.data) ? data.data : []).slice(0,12);
    const candidates = await Promise.all(pools.map(async pool => {
      const info = await client.get('networks/solana/tokens/'+pool.mint+'/info').catch(()=>null);
      return verifiedRadarTarget(pool,info?.data?.attributes)?.tokenMint;
    }));
    ids = candidates.filter((id): id is string => !!id).slice(0,6);
  }
  const today = Math.floor(Date.now()/1000/DAY)*DAY;
  const prices = await quotes(client,ids);
  const rows = await Promise.all(ids.map(async mint => {
    const asset = prices.get(mint);
    const days = asset?.price ? await history(client,mint,today) : new Map();
    const highs = Array.from({length:7},(_,i)=>days.get(i+1)?.high ?? NaN);
    const high = Math.max(...highs);
    const change = asset?.price && Number.isFinite(high) ? asset.price/high-1 : null;
    return {symbol:asset?.symbol ?? mint.slice(0,6), price:asset?.price, change};
  }));
  const visible = auto ? rows.filter(r=>r.change !== null && r.change <= -.01)
    .sort((a,b)=>a.change!-b.change!) : rows;
  const strings:Record<string,string> = {
    mode: auto ? visible.length ? 'AUTO · GT 70+' : 'NO MATCHES' : 'MY LIST',
  };
  for (let i=0;i<6;i++) {
    const row = visible[i];
    strings['symbol'+(i+1)] = row?.symbol ?? '—';
    strings['price'+(i+1)] = row?.price ? usd.format(row.price) : '—';
    strings['dip'+(i+1)] = row?.change != null ? percent.format(row.change) : '—';
  }
  return {strings};
}

const scans = new WeakMap<CoinGeckoClient,{until:number;pending:ReturnType<typeof dips>}>();
export function buyTheDip(client: CoinGeckoClient, requested: string[] = []) {
  if (requested.length) {
    const ids = [...new Set(requested)].filter(id=>mintPattern.test(id)).slice(0,6);
    if (!ids.length) throw new Error('Invalid mint');
    return dips(client,ids);
  }
  const cached = scans.get(client);
  if (cached && cached.until > Date.now()) return cached.pending;
  const pending = dips(client,[]);
  scans.set(client,{until:Date.now()+300000,pending});
  return pending;
}
