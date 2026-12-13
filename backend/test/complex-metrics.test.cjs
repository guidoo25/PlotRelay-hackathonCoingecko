require('reflect-metadata');
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {TokenPulse} = require('../dist/market/token-pulse.service');
const {WalletSources} = require('../dist/market/wallet-sources.service');
const {MarketModule} = require('../dist/market/market.module');
const mint = 'So11111111111111111111111111111111111111112';
const balances = {data:{attributes:{balances:[{address:mint,symbol:'SOL',value_usd:120}]}}};

test('no price pair or authority data does not become a fair quote or audited contract',async()=>{
  const client = {get:async path => path.endsWith('/balances') ? balances :
    path.endsWith(mint) ? {data:{attributes:{symbol:'SOL'}}} : {data:[]}, getV3: async()=>[]};
  const token = await new TokenPulse(client).forToken(mint,'1H');
  for(const field of ['priceFairnessState','spreadBps','mintActive','freezeActive','gtScore','h24ChangePct','liquidityRatioPct'])
    assert.equal(token[field],null,field);
  const wallet = await new WalletSources(client).protection(mint);
  assert.match(wallet.headerTitle,/PARTIAL/);
  assert.equal(wallet.slots[0].verified,false);
  assert.equal(wallet.slots[0].gtScore,null);
  assert.equal(wallet.slots[0].hasMintAuth,null);
});

test('Token Pet requests dedicated weekly and ATH metrics only for pet',async()=>{
  let calls = 0;
  const pulse = new TokenPulse({
    get:async path=>path.endsWith('/info') ? {data:{attributes:{mint_authority:'no',freeze_authority:'yes'}}} :
      {data:{attributes:{symbol:'SOL',coingecko_coin_id:'solana',price_change_percentage:{h24:'0'},price_usd:'10'}},
      included:[{type:'pool',attributes:{base_token_price_usd:'10',reserve_in_usd:'20000'},relationships:{base_token:{data:{id:'solana_'+mint}}}}]},
    getV3:async(path,query)=>{
      if(path!=='coins/markets') return [];
      calls++;
      assert.equal(query.ids,'solana');
      return [{id:'solana',price_change_percentage_7d_in_currency:12,ath_change_percentage:-60}];
    }
  });
  const normal = await pulse.forPoolOrToken(mint,'1H');
  assert.equal(calls,0);
  assert.equal(normal.spreadBps,0);
  assert.equal(normal.mintActive,false);
  assert.equal(normal.freezeActive,true);
  const pet = await pulse.forPoolOrToken(mint,'1H',true);
  assert.equal(calls,1);
  assert.deepEqual([pet.h24ChangePct,pet.weeklyChangePct,pet.athChangePct],[0,12,-60]);
});

test('RWA equal prices are valid, missing references never use 24h movement',async()=>{
  const [Controller] = Reflect.getMetadata('controllers',MarketModule);
  const api = Object.create(Controller.prototype);
  for (const price of [null, 20, 10]) {
    api.client = {get:async()=>({data:[{attributes:{address:mint,symbol:'ABCx',price_usd:'20',price_change_percentage:{h24:'8'}}}]}),
      getV3:async()=>[{symbol:'ABC',current_price:price}]};
    const [row] = (await api.rwas({addresses:mint})).items;
    assert.equal(row.spreadPct,price===null?null:price===20?0:100);
    assert.equal(row.referencePriceUsd,price);
  }
});

test('15d estimates preserve zero days, missing days and constant quantities',async()=>{
  const now = Math.floor(Date.now()/86400000)*86400;
  let candles=[];
  const sources = new WalletSources({get:async(path,query)=>{
    if(path.endsWith('/balances')) return balances;
    if(path.includes('/multi/')) return {data:[{attributes:{address:mint},relationships:{top_pools:{data:[{id:'solana_pool'}]}}}]};
    assert.equal(query.token,mint);
    return {data:{attributes:{ohlcv_list:candles}}};
  }});
  const missing=await sources.pnlDays(mint);
  assert.equal(missing.netPnlUsd,null);
  assert.equal(missing.moverSymbol,null);
  assert.ok(missing.days.every(d=>d.pnlUsd===null));
  candles=[12,12,10].map((close,i)=>[now-i*86400,0,0,0,close]);
  const partial=await sources.pnlDays(mint);
  assert.equal(partial.coveredDays,2);
  assert.equal(partial.complete,false);
  assert.deepEqual(partial.days.slice(-3).map(d=>d.pnlUsd),[null,20,0]);
  assert.equal(partial.netPnlUsd,20);
});
