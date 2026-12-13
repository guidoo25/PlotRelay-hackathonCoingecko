const { test } = require('node:test');
const assert = require('node:assert/strict');
const {TokenPulse} = require('../dist/market/token-pulse.service');
const {dynamicFrame,dynamicCatalog} = require('../dist/visualizations/dynamic-rives');
const id = 'dyn-trade-radar-v1';
const mints = ['6','2','4','1','5','3','7'].map(c=>c.repeat(32));
const symbols = ['SOL','JUP','BONK','WIF','JTO','USDC'];
const now = Math.floor(Date.now()/1000);
const offsets = [12,120,420,1740,11520];
const mock = {get:async path=>{
  if (path.endsWith('/trades')) {
    const mint = path.split('/')[3];
    const idx = mints.slice(0,6).indexOf(mint);
    if (idx === -1 || idx === 5) return {data:[]};
    return {data:[{attributes:{block_timestamp:new Date((now - offsets[idx])*1000).toISOString()}}]};
  }
  assert.equal(path,'networks/solana/tokens/multi/'+mints.slice(0,6).sort().join(','));
  return {data:mints.slice(0,6).map((address,i)=>({attributes:{address,symbol:symbols[i],price_usd:1+i}})).reverse()};
}};
test('radar resolves six independent states in selection order using multi + token trades',async()=>{
  let multiCalls=0;
  const tokenPulse=new TokenPulse({get:path=>{if(path.includes('/multi/')) multiCalls++; return mock.get(path)}});
  assert.ok(!dynamicCatalog(3).find(v=>v.id===id));
  assert.ok(dynamicCatalog(4).find(v=>v.id===id));
  const frame=await dynamicFrame(id,{tokenPulse,mints:[mints[0],...mints]},4);
  assert.equal(multiCalls,1);
  const {strings,numbers}=frame.bindings;
  assert.deepEqual(Object.values(numbers),[0,1,2,3,4,5]);
  symbols.forEach((s,i)=>assert.equal(strings['slot'+(i+1)+'Symbol'],s));
  assert.equal(strings.slot6Age,'—');
  if(process.env.RADAR_FIXTURE) require('node:fs').writeFileSync(process.env.RADAR_FIXTURE,JSON.stringify(frame));
});
test('wallet picks top six; missing data clears all preview values',async()=>{
  const pulse=new TokenPulse({get:async path=>path.startsWith('wallets/')?
    {data:{attributes:{balances:mints.map((address,i)=>({address,value_usd:7-i})).reverse()}}}:mock.get(path)});
  const frame=await dynamicFrame(id,{tokenPulse:pulse,wallet:'wallet'},4);
  assert.equal(frame.bindings.strings.slot1Symbol,'SOL');
  assert.equal(frame.bindings.strings.slot6Symbol,'USDC');
  const missing=await new TokenPulse({get:async()=>{throw Error('offline')}}).radar(undefined,[mints[0]]);
  assert.equal(missing.strings.slot1Price,'—');
  assert.equal(missing.strings.slot2Symbol,'—');
  assert.deepEqual(Object.values(missing.numbers),[5,5,5,5,5,5]);
  const freshPool=await new TokenPulse({get:async (path,args)=>{
    if(path.startsWith('networks/solana/tokens/multi/')) return {data:[{attributes:{address:mints[0],symbol:'FRESH',price_usd:'0.01'}}]};
    if(path.endsWith('/trades')) return {data:[]};
    if(args?.include==='top_pools') return {data:{attributes:{symbol:'FRESH'}},included:[{type:'pool',relationships:{base_token:{data:{id:'solana_'+mints[0]}}},attributes:{reserve_in_usd:'5000'}}]};
    return null;
  }}).radar(undefined,[mints[0]]);
  assert.equal(freshPool.strings.slot1Age,'NEW');
  assert.equal(freshPool.numbers.slot1State,6);
});
test('Duck Desk binds six static label colors from one batch with a short one-shot gesture', async () => {
  let multiCalls=0;
  const tokenPulse=new TokenPulse({get:path=>{if(path.includes('/multi/')) multiCalls++; return mock.get(path)}});
  const frame=await dynamicFrame('dyn-duck-desk-v1',{tokenPulse,mints},4);
  assert.equal(multiCalls,1);
  assert.equal(frame.motion,'brief');
  assert.equal(frame.bindings.strings.slot6Symbol,'USDC');
  assert.equal(frame.bindings.strings.slot6Age,'—');
  assert.deepEqual(Object.values(frame.bindings.colors),[0xff83ecb1,0xff85e3db,0xffffdb75,0xffffa76d,0xffff8492,0xffced2e1]);
  if(process.env.DUCK_FIXTURE) require('node:fs').writeFileSync(process.env.DUCK_FIXTURE,JSON.stringify(frame));
});
test('private Duck Desk source and export match the catalog',t=>{
  const fs=require('node:fs');
  const frame=dynamicCatalog(4).find(v=>v.id==='dyn-duck-desk-v1');
  const base=__dirname+'/../../design/rive-duck-desk/';
  if(!fs.existsSync(base+'scene.rml')) return t.skip('Private Rive project unavailable');
  const scene=fs.readFileSync(base+'scene.rml','utf8');
  assert.equal((scene.match(/loopValue="oneShot"/g)||[]).length,5);
  assert.ok(!scene.includes('loopValue="loop"'));
  assert.equal(require('node:crypto').createHash('sha256').update(fs.readFileSync(base+'build/'+frame.asset)).digest('hex'),frame.sha256);
});
