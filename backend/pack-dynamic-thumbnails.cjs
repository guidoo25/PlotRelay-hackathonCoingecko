const { copyFileSync, mkdirSync, readFileSync } = require('node:fs');
const { join } = require('node:path');
const { dynamicRives } = require('./dist/visualizations/dynamic-rives');

const output = join(__dirname, 'dist', 'visualization-assets');
mkdirSync(output, { recursive: true });
for (const scene of dynamicRives) {
  if (!scene.enabled) continue;
  // The registry validator permits only visualization-assets/<safe filename>.png.
  const name = scene.thumbnailUrl.split('/')[1];
  const source = join(__dirname, 'visualizations', name);
  const png = readFileSync(source);
  if (png.length < 24 || png.length > 2 * 1024 * 1024 ||
      png.subarray(0, 8).toString('hex') !== '89504e470d0a1a0a' ||
      [16, 20].some(offset => png.readUInt32BE(offset) < 1 || png.readUInt32BE(offset) > 2048)) {
    throw new Error('Invalid dynamic thumbnail: ' + name);
  }
  copyFileSync(source, join(output, name));
}
