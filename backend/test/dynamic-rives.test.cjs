const { test } = require('node:test');
const assert = require('node:assert/strict');
const { dynamicRives, dynamicFrame, dynamicCatalog } = require('../dist/visualizations/dynamic-rives');
const { CatalogController } = require('../dist/catalog.controller');
test('legacy clients never receive dynamic catalog entries', async () => {
  const c = new CatalogController({listCatalog: async () => [{id:'classic'}]});
  assert.deepEqual(await c.visualizations(), [{id:'classic'}]);
  assert.equal((await c.visualizations('1','3')).length, 1 + dynamicCatalog().length);
});
test('registered ids and assets conform to Android v1', () => {
  assert.equal(new Set(dynamicRives.map(x=>x.id)).size, dynamicRives.length);
  for (const scene of dynamicRives) {
    assert.match(scene.id, /^(seeker-)?dyn-[a-z0-9-]+-v[1-9][0-9]*$/);
    assert.ok(scene.id.length <= 64);
    assert.match(scene.sha256, /^[a-f0-9]{64}$/);
    assert.match(scene.background, /^#[a-fA-F0-9]{6}$/);
    assert.ok(scene.machine && scene.machine.length <= 96);
  }
});
test('disabled and unknown scenes never call upstream, enabled scenes return a single frame', async () => {
  const scene = dynamicRives.find(x => x.id === 'dyn-news-demo-v1');
  const wasEnabled = scene.enabled;
  let calls = 0;
  const ctx = {mint:'SOL', newsFlash:{getFlash: async query => {
    calls++;
    assert.deepEqual(query,{mint:'SOL'});
    return {headlineText:'SOLANA DAILY',sentimentState:1};
  }}};
  try {
    scene.enabled = false;
    assert.equal((await dynamicFrame(scene.id, ctx)).disabled,true);
    await assert.rejects(dynamicFrame('unknown',ctx));
    assert.equal(calls,0);
    scene.enabled = true;
    const frame = await dynamicFrame(scene.id,ctx);
    assert.equal(frame.bindings.strings.headlineText,'SOLANA DAILY');
    assert.equal(frame.bindings.numbers.sentimentState,1);
    assert.equal(calls,1);
  } finally {scene.enabled = wasEnabled;}
});

test('registry rejects unsafe keys, unsupported layouts, duplicate ids and oversized bindings', () => {
  const { validateRegistry } = require('../dist/visualizations/dynamic-rives');
  const scene = dynamicRives[0];
  for (const patch of [
    {asset:'../x.riv'}, {thumbnailUrl:'https://example.org/a.png'}, {supportedSizes:['3x1']},
    {previous:{asset:scene.asset,sha256:'bad'}}, {dataSource:'unknown'}, {refreshSeconds:0},
    {defaults:{strings:{text:'x'.repeat(257)}}}, {defaults:{numbers:{value:Infinity}}},
    {defaults:{images:Object.fromEntries(Array.from({length:9},(_,i)=>['logo'+i,'']))}},
  ]) assert.throws(()=>validateRegistry([{...scene,...patch}]));
  assert.throws(()=>validateRegistry([scene,scene]));
});

test('build filtering, AI opt-in, Seeker isolation and portfolio frames', async () => {
  const { dynamicAiCatalog } = require('../dist/visualizations/dynamic-rives');
  const scene = {...dynamicRives[0],id:'dyn-future-v1',minVersionCode:5,enabled:true,
    aiSelectable:true,dataSource:'portfolio',scope:'wallet',defaults:{booleans:{visible:true}}};
  dynamicRives.push(scene,{...scene,id:'seeker-dyn-future-v1'});
  try {
    const c = new CatalogController({listCatalog: async () => [{id:'classic',sortOrder:100}]});
    assert.ok(!(await c.visualizations('1')).some(v=>v.id===scene.id));
    assert.ok(!(await c.visualizations('1','4')).some(v=>v.id===scene.id));
    assert.ok((await c.visualizations('1','5')).some(v=>v.id===scene.id));
    assert.ok(dynamicAiCatalog(5).some(v=>v.id===scene.id));
    assert.ok(!dynamicAiCatalog(5).some(v=>v.id.startsWith('seeker-')));
    assert.equal((await dynamicFrame(scene.id,{},4)).disabled,true);
    const frame = await dynamicFrame(scene.id,{wallet:'wallet', sources:{richInsights:async wallet=>{
      assert.equal(wallet,'wallet');
      return {items:[{symbol:'SOL',h24:-6,valueUsd:25}],totalUsd:25,
        dna:{headerTitle:'SOL',gainerText:'SOL',walletState:2}};
    }}},5);
    assert.equal(frame.bindings.strings.slot1Symbol,'SOL');
    assert.equal(frame.bindings.numbers.slot1State,2);
    assert.equal(frame.bindings.strings.slot6Symbol,'');
    assert.equal(frame.bindings.booleans.visible,true);
  } finally {dynamicRives.splice(-2);}
});
