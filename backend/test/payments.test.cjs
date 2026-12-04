const assert = require('node:assert/strict');
const { test } = require('node:test');
const { randomUUID, randomBytes, createHash } = require('node:crypto');
const { Client } = require('pg');
const { DataSource } = require('typeorm');
const { Module, ValidationPipe, ConflictException } = require('@nestjs/common');
const { NestFactory } = require('@nestjs/core');
const { database } = require('../dist/database');
const { WalletAuth } = require('../dist/auth/wallet');
const { CoinGeckoClient } = require('../dist/market/coingecko.client');
const { PaymentsService } = require('../dist/payments/payments.service');
const { PaymentsController } = require('../dist/payments/payments.controller');
const { PaymentGateway } = require('../dist/payments/payment-gateway');
const { parseURL } = require('@solana/pay');

test('payments run in the existing authenticated API', { timeout: 60000 }, async () => {
  const schema = 'payment_test_' + randomBytes(8).toString('hex');
  const admin = new Client({ connectionString: process.env.DATABASE_URL });
  let db;
  let app;
  await admin.connect();
  try {
    await admin.query(`CREATE SCHEMA "${schema}"`);
    db = new DataSource({ ...database.options, schema, extra: { options: `-c search_path=${schema},public` } });
    await db.initialize();
    await db.runMigrations();
    const wallet = 'So11111111111111111111111111111111111111112';
    const [profile] = await db.query('INSERT INTO profile(wallet,name) VALUES ($1,$1) RETURNING id', [wallet]);
    const token = randomBytes(32).toString('hex');
    await db.query("INSERT INTO wallet_session VALUES ($1,$2,now()+interval '1 hour')",
      [createHash('sha256').update(token).digest('hex'),profile.id]);
    let stale = false;
    let calls = 0;
    const gateway = new PaymentGateway();
    let network = 'devnet';
    gateway.network = () => network;
    gateway.verify = async (_, signature) => {
      if (signature === '2'.repeat(88)) throw new ConflictException('Wrong recipient');
      return new Date();
    };
    gateway.jupiter = async () => ({ requestId: 'quote-id', transaction: 'mock-transaction',
      inAmount: '100000000', outAmount: '12000000' });
    class TestModule {}
    Module({ controllers: [PaymentsController], providers: [PaymentsService, WalletAuth,
      { provide: DataSource, useValue: db }, { provide: PaymentGateway, useValue: gateway },
      { provide: CoinGeckoClient, useValue: { simplePrice: async () => {
        calls++;
        return { 'usd-coin': { eur: 0.8, last_updated_at: Date.now()/1000 - (stale ? 1000 : 0) } };
      } } }] })(TestModule);
    app = await NestFactory.create(TestModule, { logger: false });
    app.useGlobalPipes(new ValidationPipe({ transform: true, whitelist: true, forbidNonWhitelisted: true }));
    await app.listen(0, '127.0.0.1');
    const base = await app.getUrl();
    async function request(path, body, auth = true) {
      const response = await fetch(base + '/payments' + path, { method: body ? 'POST' : 'GET',
        headers: { 'content-type': 'application/json', ...(auth ? { authorization: 'Bearer ' + token } : {}) },
        body: body ? JSON.stringify(body) : undefined });
      return { status: response.status, body: await response.json() };
    }
    const input = { idempotencyKey: randomUUID(), label: 'Coffee', amount: '8', currency: 'eur' };
    assert.equal((await request('',input,false)).status,401);
    assert.equal((await request('',{ ...input, amount: '-1' })).status,400);
    const results = await Promise.all([request('',input),request('',input)]);
    assert.equal(results[0].status,201);
    const order = results[0].body;
    assert.equal(order.id,results[1].body.id);
    assert.equal(calls,1);
    assert.equal(order.usdcAmountRaw,'10000000');
    const url = parseURL(new URL(order.solanaPayUrl));
    assert.equal(url.recipient,wallet);
    assert.equal(url.reference[0],order.reference);
    assert.equal(url.memo,order.id);
    assert.equal(url.amount,10);
    assert.equal((await request('',{ ...input, amount: '9' })).status,409);
    stale = true;
    assert.equal((await request('',{ ...input, idempotencyKey: randomUUID() })).status,502);
    stale = false;
    const swapInput = { inputMint: wallet, amountRaw: '100000000' };
    assert.equal((await request('/'+order.id+'/swap',swapInput)).status,400);
    const main = await db.query("UPDATE payment_order SET network='mainnet-beta' WHERE id=$1 RETURNING id",[order.id]);
    network = 'mainnet-beta';
    const quote = await request('/'+order.id+'/swap',swapInput);
    assert.equal(quote.status,201);
    assert.equal(quote.body.settlement,'swap_to_own_wallet_then_pay');
    assert.equal((await request('/'+order.id+'/swap/execute',{
      swapId: quote.body.swapId, signedTransaction: 'YWJj' })).status,400);
    assert.equal((await request('/'+order.id+'/confirm',{ signature: '2'.repeat(88) })).status,409);
    const paid = await Promise.all([1,2].map(() => request('/'+order.id+'/confirm',{ signature: '1'.repeat(88) })));
    assert.ok(paid.every(result => result.body.status === 'paid'));
    assert.equal((await request('/'+order.id+'/swap',swapInput)).status,409);
    assert.equal((await request('/'+order.id,undefined,false)).body.status,'paid');
    await db.undoLastMigration();
    await db.runMigrations();
  } finally {
    if (app) await app.close();
    if (db?.isInitialized) await db.destroy();
    await admin.query(`DROP SCHEMA IF EXISTS "${schema}" CASCADE`);
    await admin.end();
  }
});
