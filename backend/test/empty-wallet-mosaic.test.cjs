require('reflect-metadata');
const assert = require('node:assert/strict');
const { test } = require('node:test');
const { AiMosaicService } = require('../dist/ai/ai-mosaic.service');
const { VISUALIZATIONS_SEED } = require('../dist/visualizations/visualizations.seed');

test('empty connected wallet excludes holdings widgets from AI and grid fillers', async () => {
  const service = new AiMosaicService({}, { richInsights: async () => ({ items: [] }) },
    { listContext: async () => VISUALIZATIONS_SEED });
  const ids = ['pnl-sushi-belt-v1', 'portfolio-arrivals-v1', 'contract-passport-board-v1',
    'depth-cockpit-panel-v1', 'token-pet-v1'];
  let offered;
  service.askDeepSeek = async ({ catalog }) => {
    offered = catalog;
    return { blocks: [{ mode: 'grid', cells: ids.map(visualization => ({ visualization })) }] };
  };
  const result = await service.generateMosaic({ wallet: 'So11111111111111111111111111111111111111112' });
  assert.equal(result.walletType, 'empty_wallet');
  assert.ok(offered.every(item => item.scope !== 'wallet'));
  assert.ok([2,3].includes(result.spec.charts.length));
  assert.ok(offered.every(item => item.scope === 'market_discovery'));
  for (const chart of result.spec.charts) {
    assert.notEqual(VISUALIZATIONS_SEED.find(item => item.id === chart.visualization).scope, 'wallet');
  }
});

test('empty wallet shares one balance lookup across rich and protection without synthetic assets', async () => {
  const { WalletSources } = require('../dist/market/wallet-sources.service');
  const wallet = 'So11111111111111111111111111111111111111112';
  let calls = 0;
  const sources = new WalletSources({ get: async () => {
    calls++;
    return { data: { attributes: { balances: [] } } };
  } }, {});
  const rich = await sources.richInsights(wallet);
  assert.deepEqual(rich.items, []);
  assert.equal(rich.totalUsd, 0);
  assert.deepEqual((await sources.protection(wallet)).slots, []);
  assert.deepEqual((await sources.richInsights(wallet)).items, []);
  assert.equal(calls, 1);
});

test('invalid responses are not cached as zero balances', async () => {
  const { WalletSources } = require('../dist/market/wallet-sources.service');
  const wallet = 'So11111111111111111111111111111111111111112';
  const sources = new WalletSources({ get: async () => null }, {});
  await assert.rejects(sources.protection(wallet), /balances unavailable/);
  await assert.rejects(sources.richInsights(wallet), /balances unavailable/);
});

test('published Rive routes render zero without polluting balances, security or AI', async () => {
  const { MarketModule } = require('../dist/market/market.module');
  const [Controller] = Reflect.getMetadata('controllers', MarketModule);
  const api = Object.create(Controller.prototype);
  const wallet = { address: 'So11111111111111111111111111111111111111112' };
  const empty = { totalUsd: 0, items: [], dna: { headerTitle: 'NO ASSETS' } };
  api.sources = {
    richInsights: async () => empty,
    protection: async () => ({ slots: [] }),
  };
  api.whaleLake = { forWallet: async () => ({ items: [] }) };
  for (const result of [await api.richWallet(wallet, {}), await api.whaleLakeWallet(wallet)]) {
    assert.equal(result.emptyWallet, true);
    assert.equal(result.items.length, 1);
    const [item] = result.items;
    assert.equal(item.placeholder, true);
    assert.equal(item.symbol, '—');
    assert.equal(item.valueUsd, 0);
    assert.equal(item.weightPct, 0);
    assert.equal(item.h24, 0);
    assert.equal(item.state, 3);
    for (const key of ['mint','imageUrl','gtScore','liquidityUsd','top10Pct']) assert.ok(!(key in item));
  }
  assert.equal(empty.items.length, 0);
  assert.deepEqual((await api.protection(wallet)).slots, []);
  assert.equal(await api.pnlContribution(wallet), empty);
  assert.equal(await api.richWallet(wallet, {period:'7d'}), empty);
  assert.equal(await api.richWallet(wallet, {mints:wallet.address}), empty);
  const funded = { totalUsd: 123, items: [{ symbol:'SOL', valueUsd: 123 }] };
  api.sources.richInsights = async () => funded;
  assert.equal(await api.richWallet(wallet, {}), funded);
});

test('automatic discovery fills the grid with two or three market views', async () => {
  const service = new AiMosaicService({}, {}, { listContext: async () => VISUALIZATIONS_SEED });
  service.askDeepSeek = async () => null;
  const first = await service.generateMosaic({ language: 'en' });
  const second = await service.generateMosaic({ language: 'en' });
  for (const { spec } of [first, second]) {
    const cells = spec.blocks[0].cells;
    assert.ok([2,3].includes(cells.length));
    assert.equal(new Set(cells.map(c=>c.chart.visualization)).size,cells.length);
    assert.ok(cells.every(c=>!c.chart.tokenMint));
    const occupied = new Set();
    for (const { chart, placement: { x,y,width,height } } of cells) {
      assert.ok(!chart.portfolioWallet);
      const entry = VISUALIZATIONS_SEED.find(item => item.id === chart.visualization);
      assert.ok(entry.supportedSizes.includes(width+'x'+height));
      assert.ok(x + width <= 4 && y + height <= 4);
      for (let i=x; i<x+width; i++) for (let j=y; j<y+height; j++) occupied.add(i+','+j);
    }
    assert.equal(occupied.size, 16);
  }
  assert.ok(second.spec.charts.some(c=>!first.spec.charts.some(p=>p.visualization===c.visualization)));
});

test('SKR ownership never unlocks Seeker scenes in AI drafts or split cells', async () => {
  const mint = 'SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3';
  const exclusive = ['seeker-reactor-v1','seeker-observatory-v1','seeker-lighthouse-v1', 'seeker-conch-v1'];
  const service = new AiMosaicService({ get: async () => ({ data: [] }) },
    { richInsights: async () => ({totalUsd: 100, items: [{ mint, symbol: 'SKR', valueUsd: 100 }]}) },
    { listContext: async () => [...VISUALIZATIONS_SEED, ...exclusive.map(id => ({ id }))] });
  let offered;
  service.askDeepSeek = async ({ catalog }) => {
    offered = catalog;
    return { blocks: [{ mode:'grid', cells: [...exclusive, 'buy-radar-sonar-v1'].map(visualization => ({
      chart: { visualization }, miniChart: { visualization: exclusive[0] },
    })) }] };
  };
  const { spec } = await service.generateMosaic({ wallet: 'So11111111111111111111111111111111111111112' });
  assert.ok(offered.every(item => !item.id.startsWith('seeker-')));
  assert.ok(spec.charts.some(item => item.visualization === 'buy-radar-sonar-v1'));
  assert.doesNotMatch(JSON.stringify(spec), /seeker-/);
});

test('only confirmed empty balances produce zero cards across wallet endpoints', async () => {
  const { WalletSources } = require('../dist/market/wallet-sources.service');
  const { WalletOrderFlow } = require('../dist/market/wallet-order-flow.service');
  const { WhaleLake } = require('../dist/market/whale-lake.service');
  const { forWalletRive } = require('../dist/market/rive-empty-wallet');
  const address = 'So11111111111111111111111111111111111111112';
  for (const balances of [[], [{address, symbol:'SOL', value_usd:null}], null]) {
    const client = { get: async () => ({data:{attributes:{balances}}}) };
    const wallet = new WalletSources(client, {});
    for (const read of [
      () => wallet.pnl(address), () => wallet.protection(address), () => wallet.xray(address),
      () => wallet.pnlDays(address), () => wallet.richInsights(address, undefined, '7d'),
      async () => forWalletRive(await wallet.richInsights(address)),
      async () => forWalletRive(await new WhaleLake(client).forWallet(address)),
      () => new WalletOrderFlow(client).forWallet(address),
    ]) {
      if (balances === null) await assert.rejects(read, /balances unavailable/);
      else assert.equal((await read()).emptyWallet, balances.length === 0);
    }
  }
});

test('empty AI respects two or three distinct signals and ignores locked and repeated suggestions', async () => {
  const locked = new Set(['buy-radar-sonar-v1']);
  for (const count of [2, 3]) {
    const service = new AiMosaicService({}, {}, { listContext: async () => VISUALIZATIONS_SEED });
    const ids = ['buy-radar-sonar-v1', 'hot-pools-grill-v1', 'hot-pools-poker-v1', 'sector-race-v1'];
    if (count === 3) ids.push('launchyard-v1');
    service.askDeepSeek = async () => ({ blocks: [{cells: ids.map(visualization => ({chart:{visualization}}))}] });
    const {spec} = await service.generateMosaic({locked});
    assert.equal(spec.charts.length, count);
    assert.ok(spec.charts.every(c=>!locked.has(c.visualization) && !c.portfolioWallet && !c.tokenMint));
    assert.equal(spec.charts.filter(c=>c.visualization.startsWith('hot-pools')).length, 1);
    assert.equal(spec.blocks[0].cells.reduce((n,c)=>n+c.placement.height,0),4);
  }
});
