const {test} = require('node:test');
const assert = require('node:assert/strict');
const {JupiterService} = require('../dist/market/jupiter.service');
const params = { inputMint: 'USDC', outputMint: 'So11111111111111111111111111111111111111112', amount: '50000000' };
function setup(t) {
  let time = 100000;
  t.mock.method(Date, 'now', () => time);
  const fetch = t.mock.method(global, 'fetch', async () => Response.json({outAmount:'1000'}));
  const service = new JupiterService({});
  return {service, fetch, advance: ms => time += ms};
}
test('100 simultaneous users share four requests, live orders always bypass shared quotes', async t => {
  const {service,fetch,advance} = setup(t);
  await Promise.all(Array.from({length:100}, () => Promise.all([10,50,100,500].map(n =>
    service.quote({...params,amount:String(n*1e6)}, n===50?'preview':'comparison')))));
  assert.equal(fetch.mock.callCount(),4);
  assert.equal(service.stats().joined,396);
  await Promise.all([service.quote(params,'live'),service.quote(params,'live')]);
  assert.equal(fetch.mock.callCount(),6);
  advance(4999);
  await service.quote(params,'preview');
  assert.equal(fetch.mock.callCount(),6);
  advance(1);
  await service.quote(params,'preview');
  await service.quote({...params,slippageBps:75},'preview');
  assert.equal(fetch.mock.callCount(),8);
  advance(24999);
  await service.quote({...params,amount:'10000000'},'comparison');
  assert.equal(fetch.mock.callCount(),8);
  advance(1);
  await service.quote({...params,amount:'10000000'},'comparison');
  assert.equal(fetch.mock.callCount(),9);
});
test('no route only blocks the matching quote for two minutes', async t => {
  const {service,fetch,advance} = setup(t);
  fetch.mock.mockImplementationOnce(async()=>Response.json({errorCode:'COULD_NOT_FIND_ANY_ROUTE'},{status:400}));
  await assert.rejects(service.quote(params,'preview'),{status:422});
  advance(119999);
  await assert.rejects(service.quote(params,'comparison'),{status:422});
  await service.quote({...params,amount:'1'},'preview');
  advance(1);
  await service.quote(params,'preview');
  assert.equal(fetch.mock.callCount(),3);
});
test('429 honors Retry-After, increases wait and recovers', async t => {
  const {service,fetch,advance} = setup(t);
  for (const seconds of [45,60]) {
    fetch.mock.mockImplementationOnce(async()=>new Response('busy',{status:429,headers:{'retry-after':'45'}}));
    await assert.rejects(service.quote(params,'preview'),{status:429});
    advance(seconds*1000-1);
    await assert.rejects(service.quote({...params,amount:'1'},'comparison'),{status:429});
    advance(1);
  }
  await service.quote(params,'live');
  assert.equal(fetch.mock.callCount(),3);
  assert.equal(service.stats().pending,0);
});
