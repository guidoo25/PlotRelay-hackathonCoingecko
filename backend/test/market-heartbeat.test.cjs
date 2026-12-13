const { test } = require('node:test');
const assert = require('node:assert/strict');
const { TokenPulse } = require('../dist/market/token-pulse.service');
const { dynamicFrame, dynamicCatalog } = require('../dist/visualizations/dynamic-rives');
const { readFileSync } = require('node:fs');
const { createHash } = require('node:crypto');
const id = 'dyn-market-heartbeat-v1';

test('Heartbeat frame uses token timestamp or trades block_timestamp, missing/future is not stale', async t => {
  const now = 1800000000;
  t.mock.method(Date,'now',()=>now*1000);
  const attributes = {symbol:'XYZ', price_usd:'0.000000017'};
  let latestBlockTs = null;
  const tokenPulse = new TokenPulse({get: async (path, args) => {
    if (path === 'networks/solana/tokens/abc/trades') {
      return latestBlockTs ? {data:[{attributes:{block_timestamp:latestBlockTs}}]} : {data:[]};
    }
    assert.equal(path,'networks/solana/tokens/abc');
    assert.deepEqual(args,{include:'top_pools'});
    return {data:{attributes}};
  }});
  for(const [age,state] of [[0,0],[59,0],[60,1],[299,1],[300,2],[899,2],[900,3],[3599,3],[3600,4],[86400,4],[-1,5],[null,5]]) {
    attributes.last_trade_timestamp = age === null ? undefined : String(now-age);
    const {bindings} = await dynamicFrame(id,{mint:'abc',tokenPulse});
    assert.equal(bindings.numbers.beatState,state);
    assert.equal(bindings.strings.priceText,'$1.70e-8');
    assert.equal(bindings.strings.ageText === '—',state===5);
    assert.equal(bindings.strings.buysText,'—');
  }
  attributes.last_trade_timestamp = undefined;
  latestBlockTs = new Date((now - 45) * 1000).toISOString();
  const fromTrades = await dynamicFrame(id,{mint:'abc',tokenPulse});
  assert.equal(fromTrades.bindings.numbers.beatState,0);
  assert.equal(fromTrades.bindings.strings.ageText,'45s');
  const freshPulse = new TokenPulse({get: async (path) => {
    if (path.endsWith('/trades')) return {data:[]};
    return {data:{attributes:{symbol:'NEWP',price_usd:'0.002'}},included:[{type:'pool',relationships:{base_token:{data:{id:'solana_newp'}}},attributes:{address:'pool1',reserve_in_usd:'1000'}}]};
  }});
  const freshFrame = await dynamicFrame(id,{mint:'newp',tokenPulse:freshPulse});
  assert.equal(freshFrame.bindings.numbers.beatState,6);
  assert.equal(freshFrame.bindings.strings.ageText,'NEW');
  assert.equal(freshFrame.bindings.strings.statusText,'NEW');
});

test('pool base resolves mint, highest reserve reverses quote-side counts',async () => {
  const tokenPulse = new TokenPulse({get:async path=>path.includes('/pools/') ?
    {data:{relationships:{base_token:{data:{id:'solana_XYZ'}}}}} :
    {data:{attributes:{symbol:'XYZ'}},included:[1,20].map(reserve=>({
      type:'pool',relationships:{quote_token:{data:{id:'solana_XYZ'}}},
      attributes:{reserve_in_usd:reserve, transactions:{h24:{buys:reserve,sells:0}}}
    }))}});
  const {strings} = await tokenPulse.heartbeat(undefined,'pool');
  assert.equal(strings.buysText,'0');
  assert.equal(strings.sellsText,'20');
  assert.equal(strings.statusText,'NO DATA');
});

test('catalog includes a packaged preview and five supported sizes', () => {
  const entry = dynamicCatalog().find(x=>x.id===id);
  assert.equal(entry.supportedSizes.length,5);
  assert.deepEqual(readFileSync(__dirname+'/../dist/'+entry.thumbnailUrl),
    readFileSync(__dirname+'/../visualizations/'+id+'.png'));
});

test('private Heartbeat export matches the manifest', t => {
  const entry = dynamicCatalog().find(x=>x.id===id);
  const path = __dirname+'/../../design/rive-market-heartbeat/build/'+entry.asset;
  if (!require('node:fs').existsSync(path)) return t.skip('Private Rive export unavailable');
  const bytes = readFileSync(path);
  assert.equal(createHash('sha256').update(bytes).digest('hex'),entry.sha256);
  assert.equal(entry.supportedSizes.length,5);
  for(const size of entry.supportedSizes) assert.ok(bytes.includes('Card_'+size));
  assert.ok(bytes.includes(entry.machine));
});
