require("reflect-metadata");
const assert = require('node:assert/strict');
const { test } = require('node:test');
const { plainToInstance } = require('class-transformer');
const { validateSync } = require('class-validator');
const { LayoutInput } = require('../dist/panel.dto');
const { mosaicSpec } = require('../dist/mosaic');

function layout(...placements) {
  return plainToInstance(LayoutInput, {
    blocks: [{
      id: 'mosaic',
      mode: 'grid',
      cells: placements.map((placement, index) => ({
        id: `piece-${index}`,
        span: 1,
        split: 'none',
        placement,
        chart: {
          pool: '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2',
          metric: 'transactions.h24',
          preset: 'lava-v1',
        },
      })),
    }],
  });
}

test('persists placement through the validated panel layout', () => {
  const monolith = { x: 0, y: 0, width: 4, height: 2 };
  const lowerChart = { x: 0, y: 2, width: 2, height: 2 };
  const input = layout(monolith, lowerChart);
  assert.deepEqual(validateSync(input, { whitelist: true, forbidNonWhitelisted: true }), []);
  const saved = JSON.parse(JSON.stringify(mosaicSpec(input.blocks)));
  assert.deepEqual(saved.blocks[0].cells.map(cell => cell.placement), [monolith, lowerChart]);
});

test('rejects overlapping tiles and tiles that extend beyond four floors', () => {
  const monolith = { x: 0, y: 0, width: 4, height: 2 };
  assert.throws(
    () => mosaicSpec(layout(monolith, { x: 2, y: 1, width: 2, height: 2 }).blocks),
    /cannot overlap/,
  );
  assert.throws(
    () => mosaicSpec(layout({ x: 0, y: 3, width: 1, height: 2 }).blocks),
    /four-row/,
  );
});
