require('reflect-metadata');
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {WalletSources} = require('../dist/market/wallet-sources.service');
const {MarketModule} = require('../dist/market/market.module');
const {NewsFlashService} = require('../dist/market/news-flash.service');
const {RwaVaultService} = require('../dist/market/rwa-vault.service');
const {TokenPulse} = require('../dist/market/token-pulse.service');
const wallet = {address:'So11111111111111111111111111111111111111112'};
const a = 'A'.repeat(43), b = 'B'.repeat(43);
const [Controller] = Reflect.getMetadata('controllers',MarketModule);
function setup() {
  const api = Object.create(Controller.prototype);
  api.client = {
    get: async path => {
      if (path.endsWith('/balances')) return {data:{attributes:{balances:[{address:a,symbol:'SOL',value_usd:'0.12'}]}}};
      if (path.includes('/multi/')) return {data:[{attributes:{address:b,symbol:'SOL',price_usd:'0.2'}}]};
      return {data:[]};
    },
    getV3: async () => [],
  };
  api.sources = new WalletSources(api.client);
  return api;
}
test('identical symbols never transfer balances and sub-dollar positions survive selection', async () => {
  const api = setup();
  const result = await api.richWallet(wallet,{mints:[b,a].join(',')});
  assert.deepEqual(result.items.map(i=>i.mint),[b,a]);
  assert.equal(result.items[0].priceUsd,0.2);
  assert.equal(result.items[0].hasPosition,false);
  assert.equal(result.items[0].valueUsd,null);
  assert.equal(result.items[0].weightPct,null);
  assert.equal(result.items[1].valueUsd,0.12);
  assert.equal(result.items[1].hasPosition,true);
  assert.equal(result.totalUsd,null);
});
test('market-only query supplies no portfolio and unknown mints remain unknown',async()=>{
  const api=setup();
  const result=await api.richTokens({mints:a});
  assert.equal(result.noData,true);
  assert.equal(result.items[0].mint,a);
  assert.equal(result.items[0].valueUsd,null);
  assert.equal(result.totalUsd,null);
  assert.equal((await new NewsFlashService(api.client).getFlash({mint:a})).noData,true);
  assert.equal((await new RwaVaultService(api.client).inspect({mint:a,symbol:'NVDA'})).noData,true);
});
test('unavailable movement is not a flat return',async()=>{
  const result=await setup().sources.pnl(wallet.address);
  assert.equal(result.noData,true);
  assert.equal(result.unrealizedUsd,null);
  assert.equal(result.realizedUsd,null);
});
test('exact mint search does not substitute a similarly named pool',async()=>{
  const api=setup();
  api.client.get=async path=>path==='search/pools'?{data:[{attributes:{address:b}}]}:
    {data:{id:'solana_'+a,attributes:{address:a,symbol:'SOL'}}};
  const result=await api.search({q:a});
  assert.equal(result.data[0].type,'token');
  assert.equal(result.data[0].attributes.address,a);
});
test('quote-side swaps reverse direction and namesakes cannot inherit a trending rank',async()=>{
  const api=setup();
  api.client.get=async path=>path.endsWith('/info')?{}:{
    data:{attributes:{symbol:'SOL',price_usd:'3'}},
    included:[{type:'pool',attributes:{address:b,reserve_in_usd:'123',transactions:{h24:{buys:3,sells:7}}},
      relationships:{quote_token:{data:{id:'solana_'+a}},base_token:{data:{id:'solana_'+b}}}}]};
  api.client.getV3=async()=>({coins:[{item:{id:'solana',symbol:'SOL'}}]});
  const result=await new TokenPulse(api.client).forToken(a,'24H');
  assert.deepEqual(result.transactions24h,{buys:7,sells:3});
  assert.doesNotMatch(result.trendingText,/TRENDING/);
});

test('a selected position retains its share of the entire priced wallet',async()=>{
  const api=setup();
  api.client.get=async path=>path.endsWith('/balances')?{data:{attributes:{balances:[
    {address:a,symbol:'TEST',value_usd:2},{address:b,symbol:'TEST',value_usd:8},
  ]}}}:{data:[]};
  const result=await api.richWallet(wallet,{mints:a});
  assert.equal(result.totalUsd,10);
  assert.equal(result.items.length,1);
  assert.equal(result.items[0].weightPct,20);
});
test('missing tokens give a no-data response without masking rate limits',async()=>{
  const {HttpException}=require('@nestjs/common');
  const api=setup();
  api.tokenPulse={forPoolOrToken:async()=>{throw new HttpException('missing',404)}};
  assert.equal((await api.pulse({address:a},{})).noData,true);
  api.tokenPulse={forPoolOrToken:async()=>{throw new HttpException('rate limit',429)}};
  await assert.rejects(api.pulse({address:a},{}),/rate limit/);
});

test('order flow uses only requested mints, without looking up a wallet',async()=>{
  const {WalletOrderFlow}=require('../dist/market/wallet-order-flow.service');
  const pool='P'.repeat(43);
  const calls=[];
  const flow=new WalletOrderFlow({get:async path=>{
    calls.push(path);
    if(path.includes('/tokens/multi/')) return {data:[{attributes:{address:a,symbol:'A'},
      relationships:{top_pools:{data:[{id:'solana_'+pool}]}}}]};
    return {data:[{id:'solana_'+pool,attributes:{transactions:{h1:{buys:2,sells:8}}},
      relationships:{quote_token:{data:{id:'solana_'+a}}}}]};
  }});
  const result=await flow.forMints([b,a,a]);
  assert.deepEqual(result.tokens.map(t=>[t.mint,t.buys,t.sells]),[[b,null,null],[a,8,2]]);
  assert.equal(calls.length,2);
  assert.ok(calls.every(path=>!path.includes('wallets/')));
});
test('the stock picker lists supported Solana xStocks dynamically from CoinGecko and skips non-Solana tokens', async () => {
  const client = {
    getV3: async (path) => {
      if (path === 'coins/markets') {
        return [
          { id: 'nvidia-xstock', symbol: 'nvdax', image: 'https://img/nvda.png' },
          { id: 'tesla-xstock', symbol: 'tslax', image: 'https://img/tsla.png' },
          { id: 'alphabet-xstock', symbol: 'googlx', image: 'https://img/googl.png' },
          { id: 'microstrategy-xstock', symbol: 'mstrx', image: 'https://img/mstr.png' },
          { id: 'eth-only-xstock', symbol: 'ethx', image: 'https://img/eth.png' },
        ];
      }
      if (path === 'coins/list') {
        return [
          { id: 'nvidia-xstock', platforms: { solana: 'Xsc9qvGR1efVDFGLrVsmkzv3qi45LTBjeUKSPmx9qEh' } },
          { id: 'tesla-xstock', platforms: { solana: 'XsDoVfqeBukxuZHWhdvWHBhgEHjGNst4MLodqsJHzoB' } },
          { id: 'alphabet-xstock', platforms: { solana: 'XsCPL9dNWBMvFtTmwcCA5v3xWPSMEBCszbQdiLLq6aN' } },
          { id: 'microstrategy-xstock', platforms: { solana: 'XsP7xzNPvEHS1m6qfanPUGjNmdnmsLKEoNAnHjdxxyZ' } },
          { id: 'eth-only-xstock', platforms: { ethereum: '0x1234' } },
        ];
      }
      return [];
    },
  };
  const stocks = (await new RwaVaultService(client).supportedAssets()).data;
  assert.deepEqual(stocks.map(row => row.attributes.name), ['NVDAx', 'TSLAx', 'GOOGLx', 'MSTRx']);
  for (const row of stocks) {
    assert.match(row.attributes.address, /^[1-9A-HJ-NP-Za-km-z]{32,44}$/);
    assert.equal(row.relationships.base_token.data.id, 'solana_' + row.attributes.address);
  }
});

test('AI mosaic normalizer never binds non-xStock holdings like USDC to market/rwa-vault widgets', () => {
  const { AiMosaicService } = require('../dist/ai/ai-mosaic.service');
  const { VISUALIZATIONS_SEED } = require('../dist/visualizations/visualizations.seed');
  const service = new AiMosaicService({}, {}, {});
  const catalog = new Map(VISUALIZATIONS_SEED.map(v => [v.id, v]));
  const usdcMint = 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v';
  const nvdaMint = 'Xsc9qvGR1efVDFGLrVsmkzv3qi45LTBjeUKSPmx9qEh';
  const rwaMints = new Set([nvdaMint]);

  const stableOnlyWallet = {
    address: 'E9LBfA9FkqXnNF86WqN4fQJmDNUEevJruvGUJ1tPDA8E',
    walletType: 'stocks_and_stables',
    tokens: [{ symbol: 'USDC', mint: usdcMint, valueUsd: 1000, weightPct: 100, h24: 0, pnl24hUsd: 0, pool: 'P', group: 'STABLE', gtScore: 80, top10Pct: 10, liquidityUsd: 1000000, liquidityHealth: 90, isBroken: false }],
    analysis: { signals: ['stable_reserve_active'], focusToken: null },
  };
  const noXstock = service.normalizeBlocks(
    [{ id: 'b1', mode: 'grid', cells: [{ id: 'c1', span: 1, placement: { x: 0, y: 0, width: 2, height: 1 }, visualization: 'rwa-vu-console-v1', tokenSymbol: 'USDC', tokenMint: usdcMint }] }],
    stableOnlyWallet,
    catalog,
    [],
    rwaMints,
  );
  const vuChart = noXstock.charts.find(c => c.visualization === 'rwa-vu-console-v1');
  assert.ok(vuChart);
  assert.equal(vuChart.tokenMint, undefined);
  assert.equal(vuChart.tokenSymbol, undefined);

  const mixedWallet = {
    ...stableOnlyWallet,
    tokens: [...stableOnlyWallet.tokens, { symbol: 'NVDAx', mint: nvdaMint, valueUsd: 500, weightPct: 33, h24: 1, pnl24hUsd: 5, pool: 'P2', group: 'XSTOCK', gtScore: 90, top10Pct: 10, liquidityUsd: 1000000, liquidityHealth: 90, isBroken: false }],
  };
  const withXstock = service.normalizeBlocks(
    [{ id: 'b1', mode: 'grid', cells: [{ id: 'c1', span: 1, placement: { x: 0, y: 0, width: 2, height: 1 }, visualization: 'rwa-vu-console-v1', tokenSymbol: 'USDC', tokenMint: usdcMint }] }],
    mixedWallet,
    catalog,
    [],
    rwaMints,
  );
  assert.equal(withXstock.charts[0].tokenMint, nvdaMint);
  assert.equal(withXstock.charts[0].tokenSymbol, 'NVDAx');
});
