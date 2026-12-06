const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFile } = require('node:fs/promises');
const { join } = require('node:path');
const { plainToInstance } = require('class-transformer');
const { validate } = require('class-validator');
const { CatalogController } = require('../dist/catalog.controller');
const { Chart } = require('../dist/panel.dto');

test('catalogs expose decodable PNG files and gain/loss metadata', async () => {
  const controller = new CatalogController();
  const stickers = await controller.assets();
  assert.ok(stickers.some(s => s.id === 'ronnie-coleman-v1' && s.moods.includes('bullish')));
  assert.ok(stickers.some(s => s.id === 'crying-v1' && s.moods.includes('bearish')));
  assert.ok(stickers.some(s => s.id === 'biden-v1'));
  const textures = await controller.textures();
  assert.ok(textures.length >= 11);
  for (const entry of [...stickers, ...textures, ...controller.effects()]) {
    for (const field of ['assetUrl', 'thumbnailUrl']) {
      const path = entry[field].replace('sticker-assets/', 'stickers/').replace('texture-assets/', 'textures/');
      const bytes = await readFile(join(__dirname, '..', path));
      assert.equal(bytes.subarray(0, 8).toString('hex'), '89504e470d0a1a0a', path);
    }
  }
});

test('panel schema preserves anchors/effects and rejects invalid configuration', async () => {
  const input = { pool: '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2', metric: 'transactions.h24', preset: 'lava-v1', visualization: 'balance-v1',
    effects: [{ kind: 'radioactive', anchor: 'high' }],
    stickers: [{ assetId: 'ronnie-coleman-v1', x: .8, y: .25, anchor: 'high', scale: 1.5 }] };
  const options = { whitelist: true, forbidNonWhitelisted: true };
  const good = plainToInstance(Chart, input);
  assert.deepEqual(await validate(good, options), []);
  assert.equal(good.stickers[0].anchor, 'high');
  assert.equal(good.visualization, 'balance-v1');
  const bad = plainToInstance(Chart, { ...input, effects: [{ kind: 'unknown', anchor: 'high' }], stickers: [{ ...input.stickers[0], scale: 99 }] });
  assert.equal((await validate(bad, options)).length, 2);
});
