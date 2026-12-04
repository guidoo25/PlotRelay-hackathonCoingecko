const assert = require('node:assert/strict');
const { randomUUID, randomBytes, createHash } = require('node:crypto');
const { test } = require('node:test');
const { Client } = require('pg');
const { DataSource } = require('typeorm');
const { Module, ValidationPipe } = require('@nestjs/common');
const { NestFactory } = require('@nestjs/core');
const { database } = require('../dist/database');
const { ChallengesController } = require('../dist/challenges/challenges.controller');
const { ChallengesService } = require('../dist/challenges/challenges.service');
const { WalletAuth } = require('../dist/auth/wallet');
const { CoinGeckoClient } = require('../dist/market/coingecko.client');

// Each run owns a new schema. Existing tables and application data are untouched.
test('public challenge API with PostgreSQL', { timeout: 60_000 }, async t => {
  const url = process.env.CHALLENGE_TEST_DATABASE_URL || process.env.DATABASE_URL;
  assert.ok(url, 'Set CHALLENGE_TEST_DATABASE_URL or DATABASE_URL');
  const schema = 'challenge_test_' + randomBytes(8).toString('hex');
  const admin = new Client({ connectionString: url });
  await admin.connect();
  let db;
  let app;
  try {
    await admin.query(`CREATE SCHEMA "${schema}"`);
    db = new DataSource({
      ...database.options,
      url,
      schema,
      extra: { options: `-c search_path=${schema},public` },
    });
    await db.initialize();
    await db.runMigrations();

    const users = [];
    for (const name of ['Creator', 'Other', 'Visitor']) {
      const [profile] = await db.query('INSERT INTO profile(wallet,name) VALUES ($1,$2) RETURNING id', [randomUUID(), name]);
      const token = randomBytes(32).toString('hex');
      const digest = createHash('sha256').update(token).digest('hex');
      await db.query("INSERT INTO wallet_session VALUES ($1,$2,now()+interval '1 hour')", [digest, profile.id]);
      const [panel] = await db.query(`INSERT INTO dashboard(title,spec,"ownerHash","publishedAt")
        VALUES ($1,$2,$3,now()) RETURNING id`, [name + ' board', { charts: [] }, profile.id]);
      users.push({ id: profile.id, token, panelId: panel.id });
    }
    const [creator, other, visitor] = users;

    class TestModule {}
    const poolA = '11111111111111111111111111111111';
    const poolB = '22222222222222222222222222222222';
    let marketData = [];
    let marketCalls = 0;
    const market = {
      async get(path) {
        marketCalls++;
        assert.ok(path.startsWith('networks/solana/pools/multi/'));
        return { data: marketData };
      },
    };
    Module({
      controllers: [ChallengesController],
      providers: [ChallengesService, WalletAuth, { provide: DataSource, useValue: db },
        { provide: CoinGeckoClient, useValue: market }],
    })(TestModule);
    app = await NestFactory.create(TestModule, { logger: false });
    app.setGlobalPrefix('api');
    app.useGlobalPipes(new ValidationPipe({ transform: true, whitelist: true, forbidNonWhitelisted: true }));
    await app.listen(0, '127.0.0.1');
    const base = await app.getUrl();
    async function request(method, path, body, user) {
      const response = await fetch(base + '/api/' + path, {
        method,
        headers: {
          'content-type': 'application/json',
          ...(user ? { authorization: 'Bearer ' + user.token } : {}),
        },
        body: body === undefined ? undefined : JSON.stringify(body),
      });
      return { status: response.status, body: await response.json() };
    }
    let challengeId;
    let creatorParticipantId;
    const join = { dashboardId: creator.panelId, initialCapitalUsd: 200 };
    const progress = { idempotencyKey: randomUUID(), currentBalanceUsd: 350, netContributionsUsd: 100, note: 'Added savings' };

    await t.test('requires authentication and validates inputs', async () => {
      assert.equal((await request('POST', 'challenges', { title: 'Aruba', targetAmountUsd: 800 })).status, 401);
      for (const input of [
        { title: ' ', targetAmountUsd: 800 },
        { title: 'Aruba', targetAmountUsd: 0 },
        { title: 'Aruba', targetAmountUsd: 2.001 },
        { title: 'Aruba', targetAmountUsd: 800, productUrl: 'javascript:alert(1)' },
        { title: 'Aruba', targetAmountUsd: 800, endsAt: '2020-01-01T00:00:00Z' },
        { title: 'Aruba', targetAmountUsd: 800, creatorId: visitor.id },
      ]) {
        assert.equal((await request('POST', 'challenges', input, creator)).status, 400);
      }
      assert.equal((await request('GET', 'challenges/not-a-uuid')).status, 400);
      assert.equal((await request('GET', 'challenges/' + randomUUID())).status, 404);
      assert.equal((await request('GET', 'challenges?scope=mine')).status, 401);
    });

    await t.test('creates a public goal and filters owned challenges', async () => {
      const result = await request('POST', 'challenges', {
        title: 'Aruba', targetAmountUsd: 800, description: 'Our travel goal', productUrl: 'https://example.com/trip',
      }, creator);
      assert.equal(result.status, 201);
      challengeId = result.body.id;
      assert.equal(result.body.targetAmountUsd, 800);
      assert.equal(result.body.valuationSource, 'participant_specific');
      assert.equal(result.body.creator.id, creator.id);
      assert.equal(result.body.status, 'active');
      assert.equal((await request('GET', 'challenges/' + challengeId)).status, 200);
      assert.equal((await request('GET', 'challenges?q=aruba')).body.length, 1);
      assert.equal((await request('GET', 'challenges?scope=mine', undefined, creator)).body.length, 1);
      assert.equal((await request('GET', 'challenges?scope=mine', undefined, other)).body.length, 0);
    });

    await t.test('joins only with an owned, published board and preserves the initial capital on retry', async () => {
      const path = `challenges/${challengeId}/participation`;
      assert.equal((await request('PUT', path, { ...join, dashboardId: other.panelId }, creator)).status, 404);
      const [draft] = await db.query(`INSERT INTO dashboard(title,spec,"ownerHash") VALUES ('Draft',$1,$2) RETURNING id`, [{ charts: [] }, creator.id]);
      assert.equal((await request('PUT', path, { ...join, dashboardId: draft.id }, creator)).status, 404);
      const results = await Promise.all([request('PUT', path, join, creator), request('PUT', path, join, creator)]);
      assert.equal(results[0].status, 200);
      assert.equal(results[0].body.id, results[1].body.id);
      creatorParticipantId = results[0].body.id;
      assert.equal(results[0].body.currentBalanceUsd, 200);
      assert.equal(results[0].body.progressPercent, 25);
      assert.equal((await request('PUT', path, { ...join, initialCapitalUsd: 10 }, creator)).status, 409);
      await request('PUT', path, { dashboardId: other.panelId, initialCapitalUsd: 600 }, other);
      assert.equal((await request('GET', 'challenges?scope=mine', undefined, other)).body.length, 1);
    });

    await t.test('stores progress once under concurrent retries and excludes deposits from profit', async () => {
      const path = `challenges/${challengeId}/checkins`;
      assert.equal((await request('POST', path, progress, visitor)).status, 404);
      assert.equal((await request('POST', path, { ...progress, currentBalanceUsd: -1 }, creator)).status, 400);
      const results = await Promise.all([request('POST', path, progress, creator), request('POST', path, progress, creator)]);
      assert.equal(results[0].status, 201);
      assert.equal(results[0].body.id, results[1].body.id);
      assert.equal((await request('POST', path, { ...progress, currentBalanceUsd: 400 }, creator)).status, 409);
      const me = (await request('GET', `challenges/${challengeId}/participation`, undefined, creator)).body;
      assert.equal(me.currentBalanceUsd, 350);
      assert.equal(me.profitLossUsd, 50);
      assert.equal(me.remainingUsd, 450);
      const history = await request('GET', `challenges/${challengeId}/participants/${creatorParticipantId}/checkins`);
      assert.equal(history.body.length, 1);
      assert.equal(history.body[0].note, 'Added savings');
      const strangerGoal = await request('POST', 'challenges', { title: 'Other goal', targetAmountUsd: 50 }, visitor);
      assert.equal((await request('GET', `challenges/${strangerGoal.body.id}/participants/${creatorParticipantId}/checkins`)).status, 404);
    });

    await t.test('ranks progress and profit independently with pagination', async () => {
      const path = `challenges/${challengeId}/leaderboard`;
      const byProgress = (await request('GET', path)).body;
      assert.equal(byProgress[0].participant.id, other.id);
      const byProfit = (await request('GET', path + '?sort=profit')).body;
      assert.equal(byProfit[0].participant.id, creator.id);
      assert.equal(byProfit[0].profitLossUsd, 50);
      assert.equal((await request('GET', path + '?offset=1')).body[0].rank, 2);
      assert.equal((await request('GET', path + '?sort=anything')).status, 400);
      assert.equal((await request('GET', path + '?offset=-1')).status, 400);
    });

    await t.test('records losses and goal crossings and keeps snapshots in order', async () => {
      const path = `challenges/${challengeId}/checkins`;
      await request('POST', path, { idempotencyKey: randomUUID(), currentBalanceUsd: 180, netContributionsUsd: 0 }, creator);
      let me = (await request('GET', `challenges/${challengeId}/participation`, undefined, creator)).body;
      assert.equal(me.profitLossUsd, -20);
      await request('POST', path, { idempotencyKey: randomUUID(), currentBalanceUsd: 850, netContributionsUsd: 100 }, creator);
      me = (await request('GET', `challenges/${challengeId}/participation`, undefined, creator)).body;
      assert.equal(me.goalReached, true);
      assert.equal(me.progressPercent, 100);
      assert.equal(me.remainingUsd, 0);
      const history = (await request('GET', `challenges/${challengeId}/participants/${creatorParticipantId}/checkins`)).body;
      assert.deepEqual(history.map(row => row.currentBalanceUsd), [850, 180, 350]);
      // Retrying an old request returns the old response without reverting current progress.
      await request('POST', path, progress, creator);
      assert.equal((await request('GET', `challenges/${challengeId}/participation`, undefined, creator)).body.currentBalanceUsd, 850);
    });

    await t.test('only the creator can close, closure is idempotent, and writes freeze', async () => {
      const path = `challenges/${challengeId}`;
      assert.equal((await request('PUT', path + '/close', {}, other)).status, 404);
      const closed = await request('PUT', path + '/close', {}, creator);
      assert.equal(closed.body.status, 'closed');
      assert.equal((await request('PUT', path + '/close', {}, creator)).body.closedAt, closed.body.closedAt);
      assert.equal((await request('PUT', path + '/participation', { dashboardId: visitor.panelId, initialCapitalUsd: 0 }, visitor)).status, 409);
      assert.equal((await request('POST', path + '/checkins', { ...progress, idempotencyKey: randomUUID() }, creator)).status, 409);
      assert.equal((await request('POST', path + '/checkins', progress, creator)).status, 201);
      assert.equal((await request('PUT', path + '/participation', join, creator)).status, 200);
    });

    await t.test('expired goals reject new progress and migrations can roll back', async () => {
      const expired = await request('POST', 'challenges', { title: 'Expired', targetAmountUsd: 100 }, creator);
      await db.query("UPDATE goal_challenge SET ends_at=now()-interval '1 minute' WHERE id=$1", [expired.body.id]);
      assert.equal((await request('GET', `challenges/${expired.body.id}`)).body.status, 'closed');
      assert.equal((await request('PUT', `challenges/${expired.body.id}/participation`, join, creator)).status, 409);
      // Roll back through the challenge schema even when later features add migrations.
      const migrations = await db.showMigrations();
      assert.equal(migrations, false);
      let rolledBack;
      do {
        const executed = await db.query('SELECT name FROM migrations ORDER BY id DESC LIMIT 1');
        rolledBack = executed[0].name;
        await db.undoLastMigration();
      } while (!rolledBack.startsWith('PublicChallenges'));
      const [row] = await db.query("SELECT to_regclass($1) AS name", [schema + '.goal_challenge']);
      assert.equal(row.name, null);
      await db.runMigrations();
    });

    await t.test('values tracked base tokens with CoinGecko prices and updates goal progress', async () => {
      const goal = (await request('POST', 'challenges', { title: 'PS5', targetAmountUsd: 700 }, creator)).body;
      await db.query('UPDATE dashboard SET spec=$2 WHERE id=$1',
        [creator.panelId, { charts: [{ pool: poolA }, { pool: poolB }] }]);
      const path = `challenges/${goal.id}`;
      await request('PUT', path + '/participation', join, creator);
      assert.equal((await request('POST', path + '/valuation', { idempotencyKey: randomUUID() }, creator)).status, 400);
      const holdings = [{ pool: poolA, quantity: 2 }, { pool: poolB, quantity: 100 }];
      const input = { idempotencyKey: randomUUID(), holdings };
      assert.equal((await request('PUT', path + '/holdings', { ...input, holdings: [] }, creator)).status, 400);
      assert.equal((await request('PUT', path + '/holdings', { ...input, holdings: [holdings[0], holdings[0]] }, creator)).status, 400);
      assert.equal((await request('PUT', path + '/holdings', { ...input, holdings: [{ pool: poolA, quantity: -1 }] }, creator)).status, 400);
      assert.equal((await request('PUT', path + '/holdings', input, visitor)).status, 404);
      const unmapped = [{ pool: '33333333333333333333333333333333', quantity: 1 }];
      assert.equal((await request('PUT', path + '/holdings', { ...input, holdings: unmapped }, creator)).status, 400);
      // A partial price response must leave both participation and history unchanged.
      marketData = [{ id: 'solana_' + poolA, attributes: { base_token_price_usd: '100' } }];
      assert.equal((await request('PUT', path + '/holdings', input, creator)).status, 502);
      let me = (await request('GET', path + '/participation', undefined, creator)).body;
      assert.equal(me.valuationSource, 'self_reported');
      assert.equal(me.currentBalanceUsd, 200);
      marketData.push({ id: 'solana_' + poolB, attributes: { base_token_price_usd: '1' } });
      const responses = await Promise.all([
        request('PUT', path + '/holdings', input, creator),
        request('PUT', path + '/holdings', input, creator),
      ]);
      assert.equal(responses[0].status, 200);
      me = responses[0].body;
      assert.equal(me.valuationSource, 'coingecko');
      assert.equal(me.holdingsSource, 'user_entered');
      assert.equal(me.currentBalanceUsd, 300);
      assert.equal(me.profitLossUsd, 100);
      assert.ok(me.pricedAt);
      const callsBeforeRetry = marketCalls;
      await request('PUT', path + '/holdings', input, creator);
      assert.equal(marketCalls, callsBeforeRetry);
      assert.equal((await request('PUT', path + '/holdings', {
        ...input, holdings: [{ pool: poolA, quantity: 10 }],
      }, creator)).status, 409);
      assert.equal((await request('POST', path + '/checkins', progress, creator)).status, 409);
      marketData[0].attributes.base_token_price_usd = '350';
      const refresh = { idempotencyKey: randomUUID() };
      me = (await request('POST', path + '/valuation', refresh, creator)).body;
      assert.equal(me.currentBalanceUsd, 800);
      assert.equal(me.goalReached, true);
      assert.equal(me.progressPercent, 100);
      assert.equal((await request('GET', path + '/leaderboard')).body[0].valuationSource, 'coingecko');
      const history = (await request('GET', `${path}/participants/${me.id}/checkins`)).body;
      assert.equal(history.length, 2);
      assert.equal(history[0].marketPrices[0].baseTokenPriceUsd, 350);
      marketData[0].attributes.base_token_price_usd = null;
      assert.equal((await request('POST', path + '/valuation', { idempotencyKey: randomUUID() }, creator)).status, 502);
      assert.equal((await request('GET', path + '/participation', undefined, creator)).body.currentBalanceUsd, 800);
      await request('PUT', path + '/close', {}, creator);
      assert.equal((await request('POST', path + '/valuation', { idempotencyKey: randomUUID() }, creator)).status, 409);
      assert.equal((await request('POST', path + '/valuation', refresh, creator)).status, 201);
    });
  } finally {
    if (app) await app.close();
    if (db?.isInitialized) await db.destroy();
    await admin.query(`DROP SCHEMA IF EXISTS "${schema}" CASCADE`);
    await admin.end();
  }
});
