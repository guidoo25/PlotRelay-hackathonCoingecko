const {test} = require('node:test');
const assert = require('node:assert/strict');
const {TokenPulse} = require('../dist/market/token-pulse.service');

test('24h change comes from the token and missing values stay unavailable', async () => {
  const attributes = {price_usd:'272.33',price_change_percentage:{h24:'-2.1'}};
  const pulse = new TokenPulse({get: async () => ({data:{attributes}, included:[{
    type:'pool', relationships:{quote_token:{data:{id:'solana_asset'}}},
    attributes:{address:'pool',reserve_in_usd:'10000',quote_token_price_usd:'272.63',
      price_change_percentage:{h24:'99'}},
  }]})});
  assert.deepEqual(await pulse.priceComparison('asset'), {
    referencePriceUsd:'272.33',poolPriceUsd:'272.63',poolAddress:'pool',change24hPct:-2.1,
  });
  attributes.price_change_percentage.h24 = null;
  assert.equal((await pulse.priceComparison('asset')).change24hPct,null);
});

test('trade insights distinguish revoked authorities, missing data and quote-side activity', async () => {
  const pool = {type:'pool',relationships:{quote_token:{data:{id:'solana_asset'}}},
    attributes:{address:'pool',reserve_in_usd:'51000',quote_token_price_usd:'12',volume_usd:{h24:'1900'},
      transactions:{h24:{buys:3,sells:7}}}};
  const info = {gt_score:'78', mint_authority:'no', freeze_authority:'yes', is_honeypot:'no',
    holders:{distribution_percentage:{top_10:'34.5'}}};
  const pulse = new TokenPulse({
    get:async path => path.endsWith('/info') ? {data:{attributes:info}} :
      {data:{attributes:{last_trade_timestamp:'1700000000'}}, included:[pool]},
    simplePrice:async()=>({'usd-coin':{usd:0.999,last_updated_at:Date.now()/1000}}),
  });
  assert.deepEqual(await pulse.tradeInsights('asset'),{usdcUsd:0.999,poolAddress:'pool',reserveUsd:51000,
    volume24hUsd:1900,buys24h:7,sells24h:3,lastTrade:1700000000,gtScore:78,top10Pct:34.5,
    mintActive:false,freezeActive:true,honeypot:false});
  const missing = async()=>{throw new Error('No data')};
  const empty = await new TokenPulse({get:missing,simplePrice:missing}).tradeInsights('asset');
  assert.ok(Object.values(empty).every(x=>x===null));

  const fromTrades = new TokenPulse({
    get: async path => path.endsWith('/trades') ? {data:[{attributes:{block_timestamp:'2026-12-13T14:00:00Z'}}]} :
      path.endsWith('/info') ? {data:{attributes:info}} : {data:{attributes:{}}, included:[pool]},
    getV3: async () => ({ asset: { usd_24h_change: -3.5 } }),
    simplePrice: async () => ({'usd-coin':{usd:1,last_updated_at:Date.now()/1000}}),
  });
  const insight = await fromTrades.tradeInsights('asset');
  assert.equal(insight.lastTrade, Math.floor(Date.parse('2026-12-13T14:00:00Z') / 1000));
  const comp = await fromTrades.priceComparison('asset');
  assert.equal(comp.change24hPct, -3.5);
});
