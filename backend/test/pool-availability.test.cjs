const {test} = require('node:test');
const assert = require('node:assert/strict');
const {HotPoolsService} = require('../dist/market/hot-pools.service');
const {WalletSources} = require('../dist/market/wallet-sources.service');

test('hot pools distinguish missing, zero and extreme changes and keep one heat classification', async () => {
  const data = [null, '0', '1352345.7', '-15', '', '-101'].map((h24,i) => ({
    attributes: {address:'pool'+i, pool_created_at:new Date(Date.now()-3600000).toISOString(),
      reserve_in_usd:i === 0 ? '30000':'60000',price_change_percentage:{h24},
      volume_usd:{h6:'12000',h24:i === 1 ? '0':null}},
    relationships:{base_token:{data:{id:'solana_token'+i}}}
  }));
  const result = await new HotPoolsService({get:async()=>({data})}).marquee();
  assert.deepEqual(result.slots.map(s=>s.changeText),['—','0.0%','+1.4M%','-15.0%','—','—']);
  assert.equal(result.slots[0].volText,'— VOL');
  assert.equal(result.slots[1].volText,'$0 VOL');
  assert.equal(result.slots[0].poolState,2);
  assert.equal(result.slots[3].poolState,2);
  assert.equal(result.hotCountText,'4 POPPING');
  for(const slot of result.slots) assert.equal(slot.isPopping,slot.poolState===0);
});

test('missing wallet data has no fabricated liquidity or winners', async () => {
  const mint='So11111111111111111111111111111111111111112';
  const result = await new WalletSources({get:async()=>({data:[]})}).richInsights(undefined,[mint]);
  assert.equal(result.items[0].liquidityHealth,null);
  assert.equal(result.items[0].h24,null);
  assert.equal(result.dna.gainerText,'—');
  assert.equal(result.dna.loserText,'—');
});

test('reported zero liquidity and a flat market remain zero', async () => {
  const mint='So11111111111111111111111111111111111111112';
  const result = await new WalletSources({get:async path=>path.includes('/multi/') ? {
    data:[{attributes:{address:mint}, relationships:{top_pools:{data:[{id:'pool'}]}}}],
    included:[{id:'pool', type:'pool', relationships:{base_token:{data:{id:'solana_'+mint}}}, attributes:{reserve_in_usd:'0',price_change_percentage:{h24:'0'}}}]
  } : {data:[]}}).richInsights(undefined,[mint]);
  assert.equal(result.items[0].liquidityHealth,0);
  assert.equal(result.items[0].h24,0);
});
