const {test}=require('node:test');
const assert=require('node:assert/strict');
const {dynamicFrame,dynamicAiCatalog}=require('../dist/visualizations/dynamic-rives');
const mint='A'.repeat(43), pool='B'.repeat(43);
const harbor='dyn-whale-harbor-v1', bakery='dyn-market-bakery-v1';
const now=Date.now();
function mock(){
  const calls=[];
  return {calls,get:async(path,q)=>{
    calls.push(path);
    if(path.endsWith('/pools')) return {data:[]};
    if(path.endsWith('trending_pools')) return {data:[{attributes:{address:pool,name:'JUP / SOL',reserve_in_usd:'78000'},relationships:{base_token:{data:{id:'solana_'+mint}}}}]};
    if(path.endsWith('/trades')){
      const t={kind:'buy',to_token_address:mint,block_timestamp:new Date(now-120000).toISOString(),volume_in_usd:'12500'};
      return {data:[t,{...t,kind:'sell',volume_in_usd:'54000'},{...t,to_token_address:pool,volume_in_usd:'99000'},
        {...t,block_timestamp:new Date(now-90000000).toISOString(),volume_in_usd:'98000'}].map(attributes=>({attributes}))};
    }
    const end=Number(q.before_timestamp);
    return {data:{attributes:{ohlcv_list:[100000,3000,2000].map((v,i)=>[end-i*3600,0,0,0,0,v])}}};
  }};
}
test('discovery excludes sells, wrong mints, stale trades and incomplete hours',async()=>{
 for(const id of [harbor,bakery]){
  const client=mock();
  assert.equal(dynamicAiCatalog(6).find(v=>v.id===id).maxSlots,6);
  const [frame]=await Promise.all([1,2].map(()=>dynamicFrame(id,{client},6)));
  assert.equal(client.calls.length,id===harbor?3:2);
  assert.deepEqual(frame.products,[{mint,symbol:'JUP'}]);
  assert.equal(frame.bindings.strings.value1,id===harbor?'$12.5K':'+50%');
  assert.equal(frame.bindings.strings.detail1,id===harbor?'2m':'$3K');
  assert.equal(frame.bindings.strings.symbol2,'—');
 }
});
test('unavailable market does not leak preview tokens',async()=>{
 for(const id of [harbor,bakery]){
  const frame=await dynamicFrame(id,{client:{get:async()=>null}},6);
  assert.deepEqual(frame.products,[]);
  assert.equal(frame.bindings.strings.status,'NO DATA');
  assert.equal(frame.bindings.strings.value1,'—');
 }
});

test('empty wallet AI can select both discovery feeds without token or wallet bindings',async()=>{
  const {AiMosaicService}=require('../dist/ai/ai-mosaic.service');
  const service=new AiMosaicService({}, {}, {listContext:async()=>[]});
  service.askDeepSeek=async ({catalog})=>{
    assert.ok([harbor,bakery].every(id=>catalog.some(v=>v.id===id && v.scope==='market_discovery')));
    return {blocks:[{cells:[{visualization:harbor},{visualization:bakery}]}]};
  };
  const {spec}=await service.generateMosaic({build:6});
  assert.deepEqual(spec.charts.map(c=>c.visualization),[harbor,bakery]);
  assert.ok(spec.charts.every(c=>!c.tokenMint && !c.portfolioWallet));
});

test('Harbor samples liquid high-volume pools even when trending pools are empty',async()=>{
  const client=mock(), get=client.get;
  client.get=async(path,q)=>{
    if(path.endsWith('trending_pools')) return {data:[]};
    if(path.endsWith('/pools')){
      assert.equal(q.sort,'h24_volume_usd_desc');
      return get('trending_pools');
    }
    return get(path,q);
  };
  const frame=await dynamicFrame(harbor,{client},6);
  assert.equal(frame.bindings.strings.value1,'$12.5K');
  assert.equal(frame.products[0].mint,mint);
});

test('Harbor prioritizes fresh buys and fills up to six with distinct transactions under 24h',async()=>{
  const client=mock(), get=client.get;
  const trades=[10,74,75,76,77,78,79,1441,-1].map((age,i)=>({attributes:{
    kind:'buy',to_token_address:mint,tx_hash:String(i),volume_in_usd:10000+i*1000,
    block_timestamp:new Date(Date.now()-age*60000).toISOString()
  }}));
  client.get=async(p,q)=>p.endsWith('/trades')?{data:[...trades,trades[6]]}:get(p,q);
  const f=await dynamicFrame(harbor,{client},6);
  assert.equal(f.products.length,6);
  const s=f.bindings.strings;
  assert.equal(s.status,'BUY ≥ $10K · 24H');
  assert.equal(s.value1,'$10K');
  assert.equal(s.detail2,'1h 19m');
  assert.equal(s.value3,'$15K');
  assert.equal(s.value6,'$12K');
  for(let i=1;i<=6;i++) trades[i].attributes.block_timestamp=new Date(Date.now()-i*60000).toISOString();
  const fresh=await dynamicFrame(harbor,{client:{get:client.get}},6);
  assert.equal(fresh.bindings.strings.status,'BUY ≥ $10K · 1H');
  assert.equal(fresh.products.length,6);
});
