const { test } = require('node:test');
const assert = require('node:assert/strict');
const { CoinGeckoClient } = require('../dist/market/coingecko.client');

test('CoinGeckoClient does not poison inFlight when budget 429 or missing key rejects', async () => {
  const prevKey = process.env.COINGECKO_API_KEY;
  const prevRpm = process.env.COINGECKO_MAX_RPM;
  const prevFetch = global.fetch;

  try {
    process.env.COINGECKO_API_KEY = 'test-key';
    process.env.COINGECKO_MAX_RPM = '0';

    const client = new CoinGeckoClient();
    await assert.rejects(
      () => client.get('wallets/test/balances', { networks: 'solana' }),
      (err) => err && err.status === 429,
    );
    assert.equal(client.stats().inFlight, 0);

    process.env.COINGECKO_MAX_RPM = '10';
    let fetchCalls = 0;
    global.fetch = async () => {
      fetchCalls += 1;
      await new Promise((r) => setTimeout(r, 15));
      return {
        ok: true,
        status: 200,
        json: async () => ({ data: { ok: true } }),
      };
    };

    const [a, b] = await Promise.all([
      client.get('wallets/test/balances', { networks: 'solana' }),
      client.get('wallets/test/balances', { networks: 'solana' }),
    ]);
    assert.equal(fetchCalls, 1);
    assert.deepEqual(a, { data: { ok: true } });
    assert.deepEqual(b, { data: { ok: true } });
    assert.equal(client.stats().inFlight, 0);
  } finally {
    global.fetch = prevFetch;
    if (prevKey === undefined) delete process.env.COINGECKO_API_KEY;
    else process.env.COINGECKO_API_KEY = prevKey;
    if (prevRpm === undefined) delete process.env.COINGECKO_MAX_RPM;
    else process.env.COINGECKO_MAX_RPM = prevRpm;
  }
});
