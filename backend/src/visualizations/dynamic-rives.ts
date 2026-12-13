import { discovery } from '../market/discovery';
import definitions from './dynamic-rives.json';
import type { VisualizationSeed, WidgetSize } from './visualizations.seed';

import type { WalletSources } from '../market/wallet-sources.service';
import { NotFoundException } from '@nestjs/common';
import type { NewsFlashService } from '../market/news-flash.service';

import type { TokenPulse } from '../market/token-pulse.service';

import type { CoinGeckoClient } from '../market/coingecko.client';
import { buyTheDip, whatIf } from '../market/scenarios';

type Context = {
  client: CoinGeckoClient;
  tokenPulse: TokenPulse;
  wallet?: string;
  mint?: string;
  mints?: string[];
  pool?: string;
  newsFlash: NewsFlashService;
  sources: WalletSources;
};

type Bindings = {
  strings?: Record<string, string>;
  numbers?: Record<string, number>;
  booleans?: Record<string, boolean>;
  colors?: Record<string, number>;
  enums?: Record<string, string>;
  images?: Record<string, string>;
};

const providers: Record<string, (context: Context) => Promise<Bindings>> = {
  'whale-harbor': ({client}) => discovery(client,true),
  'market-bakery': ({client}) => discovery(client,false),
  async 'trade-radar'({ tokenPulse, wallet, mints, mint }) {
    return tokenPulse.radar(wallet, mints ?? (!wallet && mint ? [mint] : []));
  },
  async 'duck-desk'(context) {
    const { strings, numbers } = await providers['trade-radar'](context);
    // Bind one fill per label, avoiding six animation layers for static status colors.
    const palette = [0xff83ecb1, 0xff85e3db, 0xffffdb75, 0xffffa76d, 0xffff8492, 0xffced2e1, 0xffcf9bff];
    const colors: Record<string, number> = {};
    for (let i = 1; i <= 6; i++) {
      colors['slot'+i+'Tint'] = palette[numbers?.['slot'+i+'State'] ?? 5] ?? palette[5];
    }
    return { strings, colors };
  },
  async 'market-heartbeat'({ tokenPulse, mint, pool }) {
    return tokenPulse.heartbeat(mint, pool);
  },
  async 'news-flash'({ newsFlash, wallet, mint }) {
    const news = await newsFlash.getFlash(mint ? { mint } : wallet ? { wallet } : { coinId: 'solana' });
    const { paperTitle, tokenSymbol, priceDeltaText, headlineText, sourceText } = news;
    return {
      strings: { paperTitle: paperTitle ?? "", tokenSymbol: tokenSymbol ?? "", priceDeltaText: priceDeltaText ?? "", headlineText, sourceText: sourceText ?? "" },
      numbers: { sentimentState: news.sentimentState },
      images: { tokenLogo: news.tokenLogoUrl || '' },
    };
  },
  async portfolio({ sources, wallet }) {
    const { items, totalUsd, dna } = await sources.richInsights(wallet);
    const strings: Record<string, string> = {
      headerTitle: dna.headerTitle, primaryMetricText: '$' + totalUsd.toFixed(2),
      secondaryMetricText: dna.gainerText,
    };
    const numbers: Record<string, number> = { portfolioState: dna.walletState, totalUsd };
    const images: Record<string, string> = {};
    for (let i = 0; i < 6; i++) {
      const slot = 'slot' + (i + 1);
      const item = items[i];
      strings[slot + 'Symbol'] = item?.symbol ?? '';
      strings[slot + 'ValueText'] = item ? '$' + item.valueUsd.toFixed(2) : '';
      numbers[slot + 'State'] = item?.h24 == null ? 1 : item.h24 >= 0 ? 0 : item.h24 <= -5 ? 2 : 1;
      numbers[slot + 'ChangePct'] = item?.h24 ?? 0;
      images[slot + 'Logo'] = item?.imageUrl ?? '';
    }
    return { strings, numbers, images };
  },
  'what-if': ({client,mint,mints}) => whatIf(client,mints?.[0] ?? mint),
  'buy-the-dip': ({client,mints,mint}) => buyTheDip(client,mints ?? (mint ? [mint] : [])),
  async static() { return {}; },
};

type DynamicRive = Pick<VisualizationSeed, 'id' | 'label' | 'labelEn' | 'category' | 'scope' |
  'thumbnailUrl' | 'recommendedSize' | 'supportedSizes' | 'sortOrder' | 'aiSelectable' | 'dataSource'> & {
  enabled: boolean;
  asset: string;
  revision: number;
  minVersionCode: number;
  machine: string;
  sha256: string;
  background: string;
  motion: 'static' | 'brief' | 'ambient' | 'continuous';
  refreshSeconds: number;
  purpose?: string;
  collection?: string;
  defaults?: Bindings;
  previous?: { asset: string; sha256: string };
};

const sizes: WidgetSize[] = ['1x1','2x1','4x1','2x2','4x2'];
function validAsset(v: DynamicRive | NonNullable<DynamicRive['previous']>) {
  return /^[a-z0-9][a-z0-9-]{1,63}\.riv$/.test(v.asset) && /^[a-f0-9]{64}$/.test(v.sha256);
}

function validateBindings(bindings: Bindings) {
  for (const [group, fields] of Object.entries(bindings)) {
    if (!['strings','numbers','booleans','colors','images','enums'].includes(group) ||
        !fields || typeof fields !== 'object' || Array.isArray(fields) ||
        Object.keys(fields).length > (group === 'images' ? 8 : 64)) throw new Error('Invalid bindings: ' + group);
    for (const [key, value] of Object.entries(fields)) {
      const valid = group === 'numbers' ? typeof value === 'number' && Number.isFinite(Math.fround(value))
        : group === 'colors' ? typeof value === 'number' && Number.isInteger(value) && value >= -2147483648 && value <= 4294967295
        : group === 'booleans' ? typeof value === 'boolean'
        : typeof value === 'string' && (group === 'images' ? value === '' || (value.startsWith('https://') && value.length <= 2048)
          : value.length <= (group === 'enums' ? 96 : 256));
      if (!/^[A-Za-z_][A-Za-z0-9_]{0,63}$/.test(key) || !valid) throw new Error('Invalid property: ' + key);
    }
  }
}

export function validateRegistry(rows: DynamicRive[]) {
  const ids = new Set<string>();
  for (const v of rows) {
    if (!/^(seeker-)?dyn-[a-z0-9-]+-v[1-9][0-9]*$/.test(v.id) || v.id.length > 64 ||
        ids.has(v.id) || !validAsset(v) || (v.previous && !validAsset(v.previous)) ||
        !/^visualization-assets\/[a-z0-9-]{1,64}\.png$/.test(v.thumbnailUrl) ||
        !Object.hasOwn(providers, v.dataSource) || !v.machine?.trim() || v.machine.length > 96 ||
        !/^#[a-f0-9]{6}$/i.test(v.background) || !['static','brief','ambient','continuous'].includes(v.motion) ||
        ![v.minVersionCode, v.revision, v.refreshSeconds].every(n => Number.isSafeInteger(n) && n > 0 && n <= 2147483647) ||
        v.refreshSeconds < 60 || v.refreshSeconds > 86400 || !Number.isFinite(v.sortOrder) ||
        typeof v.enabled !== 'boolean' || typeof v.aiSelectable !== 'boolean' ||
        !['wallet','single_token','market_discovery'].includes(v.scope) ||
        !Array.isArray(v.supportedSizes) || !v.supportedSizes.includes(v.recommendedSize) ||
        !v.supportedSizes.every(s => sizes.includes(s)) || new Set(v.supportedSizes).size !== v.supportedSizes.length)
      throw new Error('Invalid dynamic Rive: ' + v.id);
    if (v.defaults) validateBindings(v.defaults);
    ids.add(v.id);
  }
  return rows;
}

export const dynamicRives = validateRegistry(definitions as DynamicRive[]);
if (process.env.PLOTRELAY_DYNAMIC_DEMO === 'true') {
  const demo = dynamicRives.find(v => v.id === 'dyn-news-demo-v1');
  if (demo) demo.enabled = true;
}

export function dynamicCatalog(build = 3) {
  return dynamicRives.filter(v => v.enabled && build >= v.minVersionCode)
    .map(({ enabled, defaults, previous, ...v }) => ({
      ...v, engine: 'rive-dynamic-v1', inAppEditor: true,
      aiSelectable: v.aiSelectable && !v.id.startsWith('seeker-'),
    }));
}

export function dynamicAiCatalog(build: number): VisualizationSeed[] {
  return dynamicCatalog(build).filter(v => v.aiSelectable).map(v => ({
    ...v, engine: 'rive', bestForWalletTypes: ['all'], supportedTokenTypes: [],
    maxSlots: ['buy-the-dip','market-bakery','whale-harbor'].includes(v.dataSource) ? 6 : 1, purpose: v.purpose || v.labelEn, usageExample: v.labelEn, assetUrl: v.asset,
  }));
}

export async function dynamicFrame(id: string, context: Context, build = 3) {
  const scene = dynamicRives.find(v => v.id === id);
  if (!scene) throw new NotFoundException();
  if (!scene.enabled || !(build >= scene.minVersionCode)) return { id, disabled: true };
  const { machine, sha256, background, motion, refreshSeconds, asset, revision, minVersionCode,
    supportedSizes, recommendedSize, thumbnailUrl, previous } = scene;
  const { products, ...bindings } = await providers[scene.dataSource](context) as Bindings & {
    products?: {mint:string;symbol:string}[];
  };
  for (const group of ['strings','numbers','booleans','colors','enums','images'] as const) {
    if (scene.defaults?.[group]) Object.assign(bindings, {
      [group]: { ...scene.defaults[group], ...bindings[group] },
    });
  }
  validateBindings(bindings);
  return { id, version: 1, machine, sha256, background, motion, refreshSeconds, asset,
    revision, minVersionCode, supportedSizes, recommendedSize, thumbnailUrl, previous, bindings, ...(products ? {products} : {}) };
}
