require('reflect-metadata');
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { NotificationsService } = require('../dist/notifications/notifications.service');
const { WidgetAlertsService } = require('../dist/notifications/widget-alerts.service');

test('NotificationsService reads, counts, updates, and filters push notifications by preference', async () => {
  let savedPrefs = null;
  const dashboards = [
    {
      spec: {
        charts: [
          { visualization: 'price-target-ascent-v1' },
          { visualization: 'shopping-cart-v1' },
          { visualization: 'news-flash-v1' },
          { visualization: 'token-pet-v1' },
        ],
      },
    },
    { spec: { charts: [{ visualization: 'news-flash-v1' }] } },
  ];

  const db = {
    query: async (sql, params = []) => {
      if (sql.includes('FROM notification_preferences') && sql.includes('AS enabled')) {
        if (!savedPrefs) return [];
        const col = sql.includes('price_targets')
          ? 'priceTargets'
          : sql.includes('news_flash')
            ? 'newsFlash'
            : sql.includes('token_moves')
              ? 'tokenMoves'
              : 'general';
        return [{ enabled: savedPrefs[col] }];
      }
      if (sql.includes('FROM notification_preferences')) {
        return savedPrefs ? [savedPrefs] : [];
      }
      if (sql.includes('FROM dashboard')) {
        return dashboards;
      }
      if (sql.includes('INSERT INTO notification_preferences')) {
        savedPrefs = {
          general: params[1],
          priceTargets: params[2],
          newsFlash: params[3],
          tokenMoves: params[4],
        };
        return [];
      }
      if (sql.includes('FROM device_fcm_token WHERE profile_id')) {
        return [{ token: 'fcm-token-1' }];
      }
      if (sql.includes('FROM device_fcm_token t')) {
        return savedPrefs && !savedPrefs.general ? [] : [{ token: 'fcm-token-1' }];
      }
      return [];
    },
  };

  const service = new NotificationsService(db);
  const initial = await service.getPreferences('profile-1');
  assert.deepEqual(initial, {
    general: true,
    priceTargets: true,
    newsFlash: true,
    tokenMoves: true,
    counts: { general: 2, priceTargets: 2, newsFlash: 2, tokenMoves: 1 },
  });

  const updated = await service.updatePreferences('profile-1', { general: false, newsFlash: false });
  assert.equal(updated.general, false);
  assert.equal(updated.priceTargets, true);
  assert.equal(updated.newsFlash, false);
  assert.equal(updated.tokenMoves, true);

  let sentCount = 0;
  service.messaging = {
    sendEachForMulticast: async (msg) => {
      sentCount += msg.tokens.length;
      return { successCount: msg.tokens.length, failureCount: 0, responses: msg.tokens.map(() => ({ success: true })) };
    },
  };

  const broadcastSkipped = await service.sendToAll('Title', 'Body', { type: 'panel' });
  assert.equal(broadcastSkipped.sent, 0);
  const newsSkipped = await service.sendToProfile('profile-1', 'News', 'Body', { type: 'widget_news' });
  assert.equal(newsSkipped.skipped, true);
  const targetSent = await service.sendToProfile('profile-1', 'Target', 'Body', { type: 'widget_target' });
  assert.equal(targetSent.sent, 1);
  assert.equal(sentCount, 1);
});

test('WidgetAlertsService skips disabled alert categories before querying market', async () => {
  let marketCalls = 0;
  const service = new WidgetAlertsService(
    {},
    {},
    {
      forPoolOrToken: async () => {
        marketCalls += 1;
        return { referencePriceUsd: 200, tokenSymbol: 'SOL', h24ChangePct: 25 };
      },
      cartPrices: async () => {
        marketCalls += 1;
        return { items: [] };
      },
    },
    {
      getFlash: async () => {
        marketCalls += 1;
        return { articleUrl: 'https://example.com', postedAt: new Date().toISOString(), tokenSymbol: 'SOL', headlineText: 'Hi' };
      },
    },
  );
  const sent = [];
  service.deliver = async (...args) => sent.push(args);

  const mint = 'A'.repeat(43);
  await service.inspectChart(
    { id: 'p1' },
    { visualization: 'price-target-ascent-v1', tokenMint: mint, entryPriceUsd: 100, targetPct: 10, targetDays: 1, createdAtMs: Date.now() - 1000 },
    new Map(),
    new Map(),
    { priceTargets: false, newsFlash: true, tokenMoves: true },
  );
  await service.inspectChart(
    { id: 'p1' },
    { visualization: 'news-flash-v1', tokenMint: mint },
    new Map(),
    new Map(),
    { priceTargets: true, newsFlash: false, tokenMoves: true },
  );
  await service.inspectChart(
    { id: 'p1' },
    { visualization: 'token-pet-v1', tokenMint: mint },
    new Map(),
    new Map(),
    { priceTargets: true, newsFlash: true, tokenMoves: false },
  );
  assert.equal(marketCalls, 0);
  assert.equal(sent.length, 0);
});
