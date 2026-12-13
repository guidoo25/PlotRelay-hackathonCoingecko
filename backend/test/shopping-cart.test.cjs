require('reflect-metadata');
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {plainToInstance} = require('class-transformer');
const {validateSync} = require('class-validator');
const {Chart} = require('../dist/panel.dto');
const {WidgetAlertsService} = require('../dist/notifications/widget-alerts.service');
const {TokenPulse} = require('../dist/market/token-pulse.service');
const {CatalogController} = require('../dist/catalog.controller');
const id = 'shopping-cart-v1';
const items = [...'ABCDEFG'].map(char => ({mint:char.repeat(43),symbol:'SAME',budgetUsdc:'12.45',targetUsd:'0.005'}));
const chart = {visualization:id,metric:'base_token_price_usd',pool:items[0].mint,preset:'lava-v1'};
test('cart accepts one through six distinct output mints with valid budgets',()=>{
  const errors = customTokens => validateSync(plainToInstance(Chart,{...chart,customTokens}),{whitelist:true,forbidNonWhitelisted:true});
  assert.deepEqual(errors(items.slice(0,6)),[]);
  assert.deepEqual(errors([{...items[0],targetUsd:undefined}]),[]);
  for(const invalid of [[],items,[items[0],items[0]],[{...items[0],budgetUsdc:'0'}],
    [{...items[0],budgetUsdc:'1.234'}],[{...items[0],targetUsd:'-1'}],
    [{...items[0],mint:'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v'}]])
    assert.ok(errors(invalid).length);
});
test('one market lookup for six independent mints preserves missing quotes',async()=>{
  let count=0;
  const service=new TokenPulse({get:async path=>{
    count++;
    assert.match(path,/tokens\/multi\//);
    return {data:[{attributes:{address:items[1].mint,price_usd:'0.005'}}]};
  }});
  const result=await service.cartPrices(items.slice(0,6).map(t=>t.mint));
  assert.equal(count,1);
  assert.deepEqual(result.items.map(t=>t.priceUsd),[null,.005,null,null,null,null]);
});
test('cart alerts only at or below target with a current price',async()=>{
  const pulse={cartPrices:async()=>({items:items.slice(0,4).map((item,i)=>({...item,priceUsd:[null,.005,.004,.006][i]}))})};
  const alerts=new WidgetAlertsService({}, {}, pulse);
  const sent=[];
  alerts.deliver=async (_,type,key)=>sent.push(key);
  await alerts.inspectChart({id:'panel'},{...chart,customTokens:items.slice(0,4)},new Map(),new Map());
  assert.deepEqual(sent,items.slice(1,3).map(t=>'panel:'+id+':'+t.mint+':0.005'));
});
test('older Android builds do not see the interactive cart',async()=>{
  const controller=new CatalogController({listCatalog:async()=>[{id}]});
  for(const version of ['5','6']) assert.equal((await controller.visualizations('1',version)).some(x=>x.id===id),version==='6');
});
