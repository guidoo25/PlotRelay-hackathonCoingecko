require('reflect-metadata');
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {dynamicFrame,dynamicAiCatalog}=require('../dist/visualizations/dynamic-rives');
const {AiMosaicService}=require('../dist/ai/ai-mosaic.service');
const {VISUALIZATIONS_SEED}=require('../dist/visualizations/visualizations.seed');
const dip='dyn-buy-the-dip-v1', sim='dyn-what-if-v1';
const a='A'.repeat(43), b='B'.repeat(43);
const fromToday=d=>Math.floor(Date.now()/86400000)*86400-86400*d;
function market(){
  const calls=[];
  return {calls,get:async (path,query)=>{
    calls.push(path);
    if(path.endsWith('/trending_pools'))return {data:[a,b].map(mint=>({
      attributes:{address:mint,base_token_price_usd:'8',reserve_in_usd:'26000',
        price_change_percentage:{h24:'-1'},transactions:{h24:{buys:56,sells:44}}},
      relationships:{base_token:{data:{id:'solana_'+mint}}}
    }))};
    if(path.endsWith('/info'))return {data:{attributes:{address:path.split('/')[3],symbol:'TEST',
      mint_authority:'no',freeze_authority:'no',gt_score:path.includes(a)?79:60}}};
    if(path.includes('/multi/'))return {data:[a,b].map(address=>({attributes:{address,symbol:address[0],price_usd:address===a?'8':'12'}}))};
    assert.ok(path.endsWith('/ohlcv/day'));
    assert.equal(query.before_timestamp,String(fromToday(0)));
    return {data:{attributes:{ohlcv_list:Array.from({length:7},(_,i)=>[fromToday(i+1),4,10,3,8,100])}}};
  }};
}
test('automatic dips share a scan and exclude low scores, manual lists preserve order',async()=>{
  const client=market();
  const frames=await Promise.all([1,2].map(()=>dynamicFrame(dip,{client},6)));
  const {strings}=frames[0].bindings;
  assert.equal(strings.symbol1,'A');
  assert.equal(strings.dip1,'-20%');
  assert.equal(strings.symbol2,'—');
  assert.equal(client.calls.filter(p=>p.endsWith('/trending_pools')).length,1);
  const manual=await dynamicFrame(dip,{client,mints:[b,a]},6);
  assert.equal(manual.bindings.strings.symbol1,'B');
  assert.equal(manual.bindings.strings.dip1,'+20%');
  assert.equal(manual.bindings.strings.dip2,'-20%');
});
test('simulation uses historical UTC opens, not current holdings or invented dates',async()=>{
  const {bindings:{strings}}=await dynamicFrame(sim,{client:market(),mint:a},6);
  assert.equal(strings.change1,'+100%');
  assert.equal(strings.value2,'$200');
  assert.equal(strings.value3,'—');
});
test('absent data and incomplete weeks are not presented as flat prices',async()=>{
  const client=market(),get=client.get;
  client.get=async (path,q)=>path.endsWith('/day')?{}:get(path,q);
  assert.equal((await dynamicFrame(dip,{client,mints:[a]},6)).bindings.strings.dip1,'—');
  assert.equal((await dynamicFrame(sim,{client,mint:a},6)).bindings.strings.value1,'—');
});
test('manual scenarios and model suggestions respect builds, locks and mint selection',async()=>{
  const service=new AiMosaicService({}, {}, {listContext:async()=>VISUALIZATIONS_SEED});
  assert.ok(!dynamicAiCatalog(5).some(v=>v.id===dip||v.id===sim));
  await assert.rejects(service.generateMosaic({preset:'dip',build:5}));
  await assert.rejects(service.generateMosaic({preset:'dip',build:6,locked:new Set([dip])}));
  service.askDeepSeek=async ({catalog})=>{
    assert.equal(catalog.find(v=>v.id===dip).maxSlots,6);
    if (catalog.some(v=>v.id===sim)) assert.match(catalog.find(v=>v.id===sim).purpose,/100/);
    return {visualization:dip,tokenMint:a,blocks:[{cells:[{visualization:dip},{visualization:sim}]}]};
  };
  for(const preset of ['dip','scenarios','auto']){
    const result=await service.generateMosaic({preset,build:6});
    const chart=result.spec.charts.find(v=>v.visualization===dip);
    assert.ok(chart);
    assert.equal(chart.tokenMint,undefined);
    if(preset==='auto')assert.ok(!result.spec.charts.some(v=>v.visualization===sim));
  }
  const result=await service.generateMosaic({preset:'what_if',build:6});
  assert.equal(result.spec.charts[0].visualization,sim);
  assert.equal(result.spec.charts[0].tokenSymbol,'SOL');
});
test('discovery skips wallet lookup and AI can simulate SOL even with other holdings',async()=>{
  const service=new AiMosaicService({}, {}, {});
  const result=await service.generateMosaic({preset:'dip',wallet:a,build:6});
  assert.equal(result.spec.charts[0].visualization,dip);
  service.loadWalletContext=async()=>({tokens:[{mint:a,symbol:'TOKEN'}],analysis:{},walletType:'other'});
  service.askDeepSeek=async()=>({visualization:sim,tokenMint:'So11111111111111111111111111111111111111112'});
  const draft=await service.generateMosaic({preset:'scenarios',wallet:a,build:6});
  assert.equal(draft.spec.charts[0].tokenSymbol,'SOL');
});
