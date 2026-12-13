// Loopback only. Run with adb reverse tcp:38129 tcp:38129 and -e dynamicDevice true.
const { createServer } = require('node:http');
const { readFileSync } = require('node:fs');
const { CatalogController } = require('../dist/catalog.controller');
const { dynamicRives, dynamicFrame, validateRegistry } = require('../dist/visualizations/dynamic-rives');
const demo = dynamicRives.find(v => v.id === 'dyn-news-demo-v1');
const scene = { ...demo, enabled: true, id: 'dyn-device-' + Date.now() + '-v1' };
validateRegistry([scene]);
dynamicRives.push(scene);
const controller = new CatalogController({ listCatalog: async () => [] });
const newsFlash = { getFlash: async () => ({
  paperTitle: 'SOLANA DAILY', headlineText: 'LIVE CATALOG TEST', tokenSymbol: 'SOL',
  priceDeltaText: '+2.4%', sourceText: 'TEST', sentimentState: 1,
}) };
createServer(async (req,res) => {
  try {
    const url = new URL(req.url, 'http://localhost');
    const build = req.headers['x-plotrelay-build'];
    if (url.pathname === '/api/' + scene.thumbnailUrl) {
      res.setHeader('Content-Type','image/png');
      return res.end(readFileSync(__dirname + '/../visualizations/news-flash-v1.png'));
    }
    if (req.headers.authorization !== 'Bearer device-test' || !build) {
      res.writeHead(403).end();
      return;
    }
    res.setHeader('Content-Type','application/json');
    if (url.pathname === '/api/visualizations') {
      return res.end(JSON.stringify(await controller.visualizations(url.searchParams.get('rive'),build)));
    }
    if (url.pathname === '/api/market/rive-v1/' + scene.id) {
      return res.end(JSON.stringify(await dynamicFrame(scene.id,{newsFlash},Number(build))));
    }
    res.writeHead(404).end();
  } catch { res.writeHead(500).end(); }
}).listen(38129,'127.0.0.1', () => console.log(scene.id));
