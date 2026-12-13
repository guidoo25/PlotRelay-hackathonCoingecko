const {test}=require('node:test');
const assert=require('node:assert/strict');
const {readFileSync}=require('node:fs');
const ts=require('typescript');

test('Worker checks the pass before R2, isolates login credentials and fails closed',async()=>{
  const source=readFileSync(__dirname+'/../../workers/rives-proxy/src/index.ts','utf8');
  const js=ts.transpileModule(source,{compilerOptions:{module:ts.ModuleKind.ESNext,target:ts.ScriptTarget.ES2022}});
  const worker=(await import('data:text/javascript;base64,'+Buffer.from(js.outputText).toString('base64'))).default;
  let reads=0;
  const env={APP_CLIENT_TOKEN:'app',CATALOG_API:'https://api.example.test/api',RIVES_BUCKET:{
    get:async()=>{reads++;return {body:'RIVE',httpEtag:'test'};}
  }};
  const original=global.fetch;
  let offline=false;
  global.fetch=async(url,options)=>{
    if(offline) throw new Error('offline');
    assert.equal(url,env.CATALOG_API+'/catalog-pass/files/pnl-ranch-v1.riv');
    assert.equal(new Headers(options.headers).has('authorization'),false);
    return options.headers['X-PlotRelay-Pass']==='valid' ? Response.json({allowed:true}) : new Response(null,{status:403});
  };
  const request=(ticket,method='GET')=>worker.fetch(new Request('https://example.test/pnl-ranch-v1.riv',{
    method,headers:{'X-PlotRelay-Client':'app','X-PlotRelay-Pass':ticket,Authorization:'Bearer test'}
  }),env);
  try {
    assert.equal((await request('')).status,403);
    assert.equal((await request('invalid','HEAD')).status,403);
    assert.equal(reads,0);
    const ok=await request('valid');
    assert.equal(await ok.text(),'RIVE');
    assert.match(ok.headers.get('Cache-Control'),/no-store/);
    offline=true;
    assert.equal((await request('valid')).status,503);
    assert.equal(reads,1);
  } finally {global.fetch=original;}
});
