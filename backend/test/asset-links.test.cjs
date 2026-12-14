const { test } = require('node:test');
const assert = require('node:assert/strict');
const express = require('express');
const { once } = require('node:events');
const { assetLinks } = require('../dist/asset-links');

test('Solana wallet association uses exact JSON MIME type without charset', async t => {
  const route = '/.well-known/assetlinks.json';
  const server = express().get(route, assetLinks).listen(0, '127.0.0.1');
  t.after(() => server.close());
  await once(server, 'listening');
  const result = await fetch('http://127.0.0.1:' + server.address().port + route, { redirect: 'error' });
  assert.equal(result.status, 200);
  assert.equal(result.headers.get('content-type'), 'application/json');
  const [link] = await result.json();
  assert.deepEqual(link.relation, ['delegate_permission/common.handle_all_urls']);
  assert.equal(link.target.package_name, 'com.plotrelay.guido');
  assert.equal(link.target.sha256_cert_fingerprints[0].replaceAll(':', '').toLowerCase(),
    '483ac7962e2c010ac31215fa8f6bf5b4c83aa9b86201889654c9416bf04b2038');
});
