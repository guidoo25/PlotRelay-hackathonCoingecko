const assert = require('node:assert/strict');
const { test } = require('node:test');
const { randomBytes, createHash } = require('node:crypto');
const { Client } = require('pg');
const { DataSource } = require('typeorm');
const { Module, ValidationPipe } = require('@nestjs/common');
const { NestFactory } = require('@nestjs/core');
const { database } = require('../dist/database');
const { WalletAuth } = require('../dist/auth/wallet');
const { PerksController, PerksService } = require('../dist/perks/perks');
const { SolanaHoldings, qualifies } = require('../dist/perks/solana-holdings');

test('exact token thresholds', () => {
  assert.equal(qualifies(100000n, 6, '0.1'), true);
  assert.equal(qualifies(99999n, 6, '0.1'), false);
  assert.equal(qualifies(1n, 0, '1.000000000000000001'), false);
  assert.equal(qualifies(0n, null, '0.1'), false);
});

test('RPC sums accounts and rejects upstream failure', async () => {
  const original = global.fetch;
  const account = amount => ({ account: { owner: 'TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA',
    data: { parsed: { type: 'account', info: { owner: 'wallet', mint: 'mint',
      tokenAmount: { amount, decimals: 6 } } } } } });
  try {
    global.fetch = async (_, options) => {
      assert.equal(JSON.parse(options.body).params[1].mint, 'mint');
      return { ok: true, json: async () => ({ result: { context: { slot: 42 },
        value: [account('40000'), account('60000')] } }) };
    };
    assert.deepEqual(await new SolanaHoldings().balance('wallet', 'mint'), { amount: 100000n, decimals: 6, slot: 42 });
    global.fetch = async () => ({ ok: true, json: async () => ({ error: { code: -1 } }) });
    await assert.rejects(new SolanaHoldings().balance('wallet', 'mint'), /could not be verified/);
  } finally { global.fetch = original; }
});

test('perk campaign HTTP lifecycle', { timeout: 60000 }, async () => {
  const schema = 'perk_test_' + randomBytes(8).toString('hex');
  const admin = new Client({ connectionString: process.env.DATABASE_URL });
  let db;
  let app;
  await admin.connect();
  try {
    await admin.query(`CREATE SCHEMA "${schema}"`);
    db = new DataSource({ ...database.options, schema, extra: { options: `-c search_path=${schema},public` } });
    await db.initialize();
    await db.runMigrations();
    const users = [];
    for (const wallet of ['11111111111111111111111111111111', 'So11111111111111111111111111111111111111112']) {
      const [profile] = await db.query('INSERT INTO profile(wallet,name) VALUES ($1,$1) RETURNING id', [wallet]);
      const token = randomBytes(32).toString('hex');
      await db.query("INSERT INTO wallet_session VALUES ($1,$2,now()+interval '1 hour')",
        [createHash('sha256').update(token).digest('hex'), profile.id]);
      users.push(token);
    }
    let amount = 100000n;
    class TestModule {}
    Module({ controllers: [PerksController], providers: [PerksService, WalletAuth,
      { provide: DataSource, useValue: db }, { provide: SolanaHoldings,
        useValue: { balance: async () => ({ amount, decimals: 6, slot: 42 }) } }] })(TestModule);
    app = await NestFactory.create(TestModule, { logger: false });
    app.useGlobalPipes(new ValidationPipe({ transform: true, whitelist: true, forbidNonWhitelisted: true }));
    await app.listen(0, '127.0.0.1');
    const base = await app.getUrl();
    async function request(method, path, body, token) {
      const response = await fetch(base + '/perks' + path, { method,
        headers: { 'content-type': 'application/json', ...(token ? { authorization: 'Bearer ' + token } : {}) },
        body: body === undefined ? undefined : JSON.stringify(body) });
      return { status: response.status, body: await response.json() };
    }
    const input = { merchantName: 'Cafe', title: 'Jensen week', benefit: 'Free cream with a coffee',
      tokenMint: 'So11111111111111111111111111111111111111112', tokenSymbol: 'TEST',
      minimumBalance: '0.1', startsAt: new Date(Date.now() - 10000).toISOString(),
      endsAt: new Date(Date.now() + 60000).toISOString() };
    assert.equal((await request('POST', '', input)).status, 401);
    assert.equal((await request('POST', '', { ...input, minimumBalance: '0' }, users[0])).status, 400);
    assert.equal((await request('POST', '', { ...input, minimumBalance: 0.1 }, users[0])).status, 400);
    const created = await request('POST', '', input, users[0]);
    assert.equal(created.status, 201);
    const path = '/' + created.body.id;
    assert.equal((await request('GET', '')).body.length, 1);
    assert.equal((await request('GET', path + '/eligibility')).status, 401);
    assert.equal((await request('GET', path + '/eligibility', undefined, users[0])).body.eligible, true);
    amount = 99999n;
    assert.equal((await request('GET', path + '/eligibility', undefined, users[0])).body.eligible, false);
    assert.equal((await request('PUT', path + '/close', {}, users[1])).status, 404);
    assert.equal((await request('PUT', path + '/close', {}, users[0])).status, 200);
    assert.equal((await request('PUT', path + '/close', {}, users[0])).status, 200);
    assert.equal((await request('GET', path + '/eligibility', undefined, users[0])).body.reason, 'campaign_inactive');
    assert.equal((await request('GET', '')).body.length, 0);
    await db.undoLastMigration();
    await db.runMigrations();
  } finally {
    if (app) await app.close();
    if (db?.isInitialized) await db.destroy();
    await admin.query(`DROP SCHEMA IF EXISTS "${schema}" CASCADE`);
    await admin.end();
  }
});
