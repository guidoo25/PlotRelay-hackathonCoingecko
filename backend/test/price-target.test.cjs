require('reflect-metadata');
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {WidgetAlertsService} = require('../dist/notifications/widget-alerts.service');

for (const [visualization, targetPct, price] of [
  ['price-target-ascent-v1', 10, 110],
  ['price-target-darkroom-v1', -10, 90],
]) {
  test(visualization + ' tracks by mint without holdings and checks deadline and direction', async () => {
    const mint = 'A'.repeat(43);
    const chart = {visualization, pool:'B'.repeat(43), tokenMint:mint, entryPriceUsd:100,
      targetPct, targetDays:1, createdAtMs:Date.now() - 60000};
    let quote = 100;
    const sent = [];
    const service = new WidgetAlertsService({}, {}, {
      forPoolOrToken: async address => {
        assert.equal(address, mint);
        return {referencePriceUsd:quote, tokenSymbol:'TEST'};
      },
    });
    service.deliver = async (...args) => sent.push(args);
    const inspect = () => service.inspectChart({id:'test'},chart,new Map(),new Map());
    await inspect();
    quote = null;
    await inspect();
    assert.equal(sent.length,0);
    quote = price;
    await inspect();
    assert.equal(sent.length,1);
    assert.equal(sent[0][1],'widget_target');
    chart.createdAtMs -= 86400000;
    await inspect();
    assert.equal(sent.length,1);
  });
}
