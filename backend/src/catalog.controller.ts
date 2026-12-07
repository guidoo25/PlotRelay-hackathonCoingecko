import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Controller, Get } from '@nestjs/common';
import { mosaicTemplates, presets } from './styles';

@Controller()
export class CatalogController {
  @Get('visualizations') async visualizations() {
    return JSON.parse(await readFile(join(__dirname, '../visualizations/catalog.json'), 'utf8'));
  }
  @Get('chart-effects') effects() {
    return [];
  }
  @Get('style-presets') styles() { return presets; }

  @Get('stickers') async assets() {
    const entries: { id: string; label: string; category?: string; glyph?: string; ext?: string }[] = JSON.parse(
      await readFile(join(__dirname, '../stickers/catalog.json'), 'utf8'),
    );
    return entries.map((entry) => {
      const ext = entry.ext || 'png';
      return {
        ...entry,
        assetUrl: `sticker-assets/${entry.id}.${ext}`,
        thumbnailUrl: `sticker-assets/${entry.id}.${ext}`,
      };
    });
  }

  @Get('textures') async textures() {
    const entries: { id: string; label: string; mode: string }[] = JSON.parse(
      await readFile(join(__dirname, '../textures/catalog.json'), 'utf8'),
    );
    return entries.map((entry) => ({
      ...entry,
      assetUrl: 'texture-assets/' + entry.id + '.png',
      thumbnailUrl: 'texture-assets/' + entry.id + '-thumb.png',
    }));
  }

  @Get('mosaic-templates') templates() { return mosaicTemplates; }

  @Get('visualizations/context')
  visualizationContext() {
    return [
      {
        id: 'balance-v1',
        label: 'Balance de Wallet',
        labelEn: 'Wallet Balance',
        engine: 'rive',
        dataSource: 'market/wallets/:address',
        bestForWalletTypes: ['all', 'memecoin_whale', 'xstocks_trader', 'stocks_and_stables'],
        purpose: 'Muestra el valor total en USD de la wallet y la distribución principal de activos.',
      },
      {
        id: 'orbit-assets-v1',
        label: 'Órbita de Activos',
        labelEn: 'Asset Orbit',
        engine: 'rive',
        dataSource: 'market/wallets/:address',
        bestForWalletTypes: ['memecoin_whale', 'xstocks_trader', 'stocks_and_stables'],
        purpose: 'Visualiza los principales tokens de la wallet orbitando según su peso en USD.',
      },
      {
        id: 'portfolio-honeycomb-v2',
        label: 'Panal de Portafolio',
        labelEn: 'Portfolio Honeycomb',
        engine: 'rive',
        dataSource: 'market/wallets/:address',
        bestForWalletTypes: ['memecoin_whale', 'stocks_and_stables'],
        purpose: 'Muestra la composición multi-token de la cartera en celdas hexagonales.',
      },
      {
        id: 'trade-harvest-v1',
        label: 'Huerto de Trades',
        labelEn: 'Trade Harvest',
        engine: 'rive',
        dataSource: 'market/wallets/:address/pnl',
        bestForWalletTypes: ['memecoin_whale', 'xstocks_trader', 'stocks_and_stables'],
        purpose: 'Convierte los Top 12 activos de Solana en 12 parcelas (brotes menta si suben en 24h, tocones coral si bajan y flor lila si >= 65% están en verde).',
      },
      {
        id: 'pnl-two-layer-tide-v1',
        label: 'Marea de PnL',
        labelEn: 'PnL Tide',
        engine: 'rive',
        dataSource: 'market/wallets/:address/pnl',
        bestForWalletTypes: ['xstocks_trader', 'stocks_and_stables'],
        purpose: 'Muestra el cambio neto en USD (positivo o negativo) con animación de marea.',
      },
      {
        id: 'pnl-honeycomb-v1',
        label: 'Panal de PnL',
        labelEn: 'PnL Honeycomb',
        engine: 'rive',
        dataSource: 'market/wallets/:address/pnl',
        bestForWalletTypes: ['xstocks_trader', 'stocks_and_stables'],
        purpose: 'Rellena celdas hexagonales según cuántos tokens del portafolio están en ganancia.',
      },
      {
        id: 'wallet-protection-v1',
        label: 'Protección de Wallet',
        labelEn: 'Wallet Protection Pack',
        engine: 'rive',
        dataSource: 'market/wallets/:address/protection',
        bestForWalletTypes: ['memecoin_whale', 'xstocks_trader'],
        purpose: 'Audita los Top 4 tokens con CoinGecko GT Score, Mint/Freeze Authority y concentración de Top 10 holders; alerta visualmente si hay riesgo.',
      },
      {
        id: 'xray-wallet-v1',
        label: 'Rayos X de Wallet',
        labelEn: 'X-Ray Leather Wallet',
        engine: 'rive',
        dataSource: 'market/wallets/:address/xray',
        bestForWalletTypes: ['memecoin_whale'],
        purpose: 'Separa activos líquidos reales (>= $10) del polvo/spam (< $10) y muestra desbordamiento cuando hay exceso de tokens basura.',
      },
      {
        id: 'rwa-spread-v1',
        label: 'Spread RWA Solana',
        labelEn: 'Solana RWA Spread',
        engine: 'rive',
        dataSource: 'market/rwas',
        bestForWalletTypes: ['xstocks_trader', 'stocks_and_stables'],
        purpose: 'Compara el precio on-chain en Solana de 8 xStocks (NVDAx, TSLAx, GOOGLx, MSTRx, AAPLx, AMZNx, METAx, COINx) contra el mercado RWA agregado e indica horario NYSE.',
      },
      {
        id: 'prism-yield-v1',
        label: 'Prisma de Staking',
        labelEn: 'Staking Prism',
        engine: 'rive',
        dataSource: 'market/wallets/:address/staking',
        bestForWalletTypes: ['stocks_and_stables', 'all'],
        purpose: 'Muestra posiciones de staking nativo en Solana, estado de delegación y recompensas por época.',
      },
      {
        id: 'order-flow-grid-v1',
        label: 'Flujo de Órdenes',
        labelEn: 'Order Flow Grid',
        engine: 'rive',
        dataSource: 'market/wallets/:address/order-flow',
        bestForWalletTypes: ['memecoin_whale', 'xstocks_trader'],
        purpose: 'Resume compras vs ventas recientes en los pools principales de la wallet.',
      },
      {
        id: 'gm-rekt-clock-v1',
        label: 'Reloj GM / REKT',
        labelEn: 'GM / REKT Clock',
        engine: 'rive',
        dataSource: 'market/pools/:address/ohlcv',
        bestForWalletTypes: ['memecoin_whale', 'all'],
        purpose: 'Indicador rápido de sentimiento según el pulso horario del pool.',
      },
    ];
  }
}
