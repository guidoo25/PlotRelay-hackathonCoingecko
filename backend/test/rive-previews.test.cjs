const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
test('public Rive previews accept only small PNG objects under previews',async()=>{
  const code=readFileSync(__dirname+'/../../workers/rive-previews/index.js');
  const worker=(await import('data:text/javascript;base64,'+code.toString('base64'))).default;
  const obj={body:'PNG',size:3,httpEtag:'"a"',httpMetadata:{contentType:'image/png'}};
  let calls=0;
  const read=async key=>{calls++;assert.equal(key,'previews/market-heartbeat-v1.png');return obj};
  const get=(path,method='GET')=>worker.fetch(new Request('https://example.test/'+path,{method}),{RIVES_BUCKET:{get:read,head:read}});
  const path='previews/market-heartbeat-v1.png';
  for(const name of ['previews/x-v1.riv','previews/foo/bar.png','avatars/foo.png','previews/../token.png'])
    assert.equal((await get(name)).status,404);
  assert.equal((await get(path,'PUT')).status,405);
  assert.equal(calls,0);
  assert.equal(await (await get(path)).text(),'PNG');
  assert.equal((await get(path,'HEAD')).body,null);
  obj.size=2097153;
  assert.equal((await get(path)).status,404);
  obj.size=3;
  obj.httpMetadata.contentType='application/octet-stream';
  assert.equal((await get(path)).status,404);
});
