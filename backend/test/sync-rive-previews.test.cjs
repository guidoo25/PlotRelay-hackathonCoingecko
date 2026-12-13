const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const { join } = require('node:path');
const { tmpdir } = require('node:os');
const { spawnSync } = require('node:child_process');

test('sync retries only missing thumbnails and leaves completed uploads alone', t => {
  const root = fs.mkdtempSync(join(tmpdir(), 'rive-sync-test-'));
  t.after(() => fs.rmSync(root, {recursive:true, force:true}));
  const modules = join(root,'scripts/r2/node_modules');
  for (const folder of ['@rive-app/canvas','puppeteer-core','.bin'])
    fs.mkdirSync(join(modules,folder),{recursive:true});
  const project = join(root,'design/rive-test/build');
  fs.mkdirSync(project,{recursive:true});
  fs.writeFileSync(join(project,'test-v1.riv'),'RIVE sample');
  const script = join(root,'scripts/sync-rives-r2.sh');
  fs.copyFileSync(join(__dirname,'../../scripts/sync-rives-r2.sh'),script);
  fs.writeFileSync(join(root,'scripts/r2/render-preview.mjs'),
    "import fs from 'node:fs'; fs.writeFileSync(process.argv[3], 'PNG')");
  fs.writeFileSync(join(modules,'.bin/wrangler'),`#!/bin/bash
echo "$4" >> requests
if [[ "$4" == *.png && "$FAIL" == 1 ]]; then exit 1; fi
`,{mode:0o755});
  const run = (fail, ...args) => spawnSync('bash',[script,...args],{cwd:root,encoding:'utf8',
    env:{PATH:process.env.PATH,R2_BUCKET:'test',FAIL:String(fail)}});
  assert.equal(run(1).status,1);
  assert.equal(run(0).status,0);
  assert.equal(run(0).status,0);
  assert.equal(run(0,'--preview-only','test-v1').status,0);
  assert.deepEqual(fs.readFileSync(join(root,'requests'),'utf8').trim().split('\n'),[
    'test/test-v1.riv','test/test-v1-mosaic-v2.riv',...Array(3).fill('test/previews/test-v1.png')
  ]);
});
