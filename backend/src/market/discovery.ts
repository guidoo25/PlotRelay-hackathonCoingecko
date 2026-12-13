import type { CoinGeckoClient } from './coingecko.client';

const usd = new Intl.NumberFormat('en-US', {style:'currency',currency:'USD',notation:'compact',maximumFractionDigits:1});
const address = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;
const hour = 3600;
type Pool = {mint:string; pool:string; symbol:string};
type Hit = Pool & {age?:number; score:number; value:string; detail:string};
const positive = (v:unknown) => (typeof v === 'number' || typeof v === 'string') && Number.isFinite(+v) && +v > 0 ? +v : 0;

async function inspect(client:CoinGeckoClient, p:Pool, harbor:boolean, now:number):Promise<Hit[]|Hit|null> {
  const path = 'networks/solana/pools/' + p.pool;
  if (harbor) {
    const res = await client.get(path+'/trades',{trade_volume_in_usd_greater_than:'9999'});
    if (!Array.isArray(res?.data)) throw Error('Missing trades');
    const trades = new Map<string,Hit>();
    for (const row of res.data) {
      const t = row?.attributes;
      if (t?.to_token_address !== p.mint || t.from_token_address === p.mint || t.kind !== 'buy' || t.is_anomalous) continue;
      const elapsed = now - Date.parse(t.block_timestamp)/1000;
      const amount = positive(t.volume_in_usd);
      if (!(elapsed >= 0 && elapsed < 24*hour && amount >= 10000)) continue;
      const key = t.tx_hash || row.id || t.block_timestamp + ':' + amount;
      if ((trades.get(key)?.score ?? 0) >= amount) continue;
      const minutes = Math.floor(elapsed/60);
      const detail = minutes < 1 ? '<1m' : minutes < 60 ? minutes+'m'
        : Math.floor(minutes/60)+'h '+(minutes%60)+'m';
      trades.set(key,{...p,score:amount,age:elapsed,value:usd.format(amount),detail});
    }
    return [...trades.values()];
  }
  const end = Math.floor(now/hour)*hour;
  const res = await client.get(path+'/ohlcv/hour',{currency:'usd',aggregate:'1',limit:'3',before_timestamp:String(end)});
  const rows = res?.data?.attributes?.ohlcv_list;
  if (!Array.isArray(rows)) throw Error('Missing candles');
  const volume = (n:number) => positive(rows.find((r:unknown) => Array.isArray(r) && Number(r[0]) === end-n*hour)?.[5]);
  const last = volume(1), prior = volume(2);
  if (prior < 1000 || last <= prior) return null;
  const score = (last/prior-1)*100;
  return {...p,score,value:score < 1 ? '<1%' : '+'+Math.round(score)+'%',detail:usd.format(last)};
}

async function scan(client:CoinGeckoClient, harbor:boolean) {
  const now = Date.now()/1000;
  const [trending, active] = await Promise.all([
    client.get('networks/solana/trending_pools',{page:'1'}).catch(()=>null),
    harbor ? client.get('networks/solana/pools',{page:'1',sort:'h24_volume_usd_desc'}).catch(()=>null) : null,
  ]);
  const pools = new Map<string,Pool>();
  const rows = (res: any) => Array.isArray(res?.data) ? res.data : [];
  // Reserve half the sample for trending pools while including large liquid markets.
  for (const row of [...rows(active).filter((r:any) => positive(r?.attributes?.reserve_in_usd) >= 25000).slice(0,5), ...rows(trending), ...rows(active)]) {
    const a = row?.attributes;
    const id = row?.relationships?.base_token?.data?.id;
    if (typeof id !== 'string' || !id.startsWith('solana_') || !address.test(id.slice(7)) ||
        !address.test(a?.address ?? '') || positive(a.reserve_in_usd) < 25000) continue;
    const mint = id.slice(7);
    if (!pools.has(mint)) pools.set(mint,{mint,pool:a.address,symbol:String(a.name ?? '').split('/')[0].trim().slice(0,10) || mint.slice(0,6)});
    if (pools.size === 10) break;
  }
  const checks = await Promise.allSettled([...pools.values()].map(p=>inspect(client,p,harbor,now)));
  const ranked = checks.flatMap<Hit>(r=>r.status==='fulfilled' && r.value ? r.value : [])
    .sort((a,b)=>b.score-a.score || (a.age ?? 0)-(b.age ?? 0));
  const hits: Hit[] = [];
  const seen = new Set<string>();
  // Prefer distinct tokens within each window, then fill with separate purchases.
  for (const older of [false,true]) {
    const repeats: Hit[] = [];
    for (const hit of ranked) {
      if (((hit.age ?? 0) >= hour) !== older) continue;
      if (seen.has(hit.mint)) repeats.push(hit);
      else {
        seen.add(hit.mint);
        hits.push(hit);
      }
      if (hits.length === 6) break;
    }
    hits.push(...repeats.slice(0,6-hits.length));
    if (hits.length === 6 || !harbor) break;
  }
  const window = hits.some(hit => (hit.age ?? 0) >= hour) ? '24H' : '1H';
  const strings: Record<string,string> = {status:hits.length ? (harbor ? 'BUY ≥ $10K · '+window : 'VOLUME · 1H VS PREV')
    : !Array.isArray(trending?.data) || (harbor && !Array.isArray(active?.data)) || checks.some(r=>r.status==='rejected') ? 'NO DATA' : 'NO MATCHES'};
  for (let i=1;i<=6;i++) {
    const hit=hits[i-1];
    strings['symbol'+i]=hit?.symbol ?? '—';
    strings['value'+i]=hit?.value ?? '—';
    strings['detail'+i]=hit?.detail ?? '';
  }
  return {strings, products:hits.map(({mint,symbol})=>({mint,symbol}))};
}

const cache = new WeakMap<CoinGeckoClient,Map<boolean,{until:number;result:ReturnType<typeof scan>}>>();
export function discovery(client:CoinGeckoClient, harbor:boolean) {
  let entries = cache.get(client);
  if (!entries) cache.set(client,entries=new Map());
  const now = Date.now();
  const entry = entries.get(harbor);
  if (entry && entry.until > now) return entry.result;
  const result = scan(client,harbor);
  entries.set(harbor,{until:harbor ? now+300000 : (Math.floor(now/3600000)+1)*3600000,result});
  return result;
}
