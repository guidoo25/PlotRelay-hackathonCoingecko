import { createHash } from 'node:crypto';
import { Injectable, Logger, OnApplicationBootstrap, OnModuleDestroy } from '@nestjs/common';
import { DataSource } from 'typeorm';
import { Dashboard } from '../dashboard.entity';
import { NewsFlashService } from '../market/news-flash.service';
import { TokenPulse } from '../market/token-pulse.service';
import type { Chart } from '../panel.dto';
import { VISUALIZATIONS_SEED } from '../visualizations/visualizations.seed';
import { NotificationsService } from './notifications.service';

const DAY = 86_400_000;
const INTERVAL = 60 * 60_000;
const PRICE_TARGETS = new Set(['price-target-ascent-v1', 'price-target-darkroom-v1']);
const SINGLE_TOKEN = new Set(VISUALIZATIONS_SEED.filter(item => item.scope === 'single_token').map(item => item.id));
const ALERT_SCENES = [...new Set([...SINGLE_TOKEN, ...PRICE_TARGETS, 'shopping-cart-v1', 'news-flash-v1'])];
const ADDRESS = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;
type AlertFlags = {
  priceTargets: boolean;
  newsFlash: boolean;
  tokenMoves: boolean;
};
const ALL_ENABLED: AlertFlags = { priceTargets: true, newsFlash: true, tokenMoves: true };

@Injectable()
export class WidgetAlertsService implements OnApplicationBootstrap, OnModuleDestroy {
  private readonly logger = new Logger(WidgetAlertsService.name);
  private timer?: NodeJS.Timeout;
  private stopped = false;

  constructor(
    private readonly db: DataSource,
    private readonly push: NotificationsService,
    private readonly pulse: TokenPulse,
    private readonly news: NewsFlashService,
  ) {}

  async onApplicationBootstrap() {
    if (!this.push.enabled || process.env.WIDGET_ALERTS_ENABLED === 'false') return;
    await this.db.query(`
      CREATE TABLE IF NOT EXISTS widget_push_event (
        profile_id uuid NOT NULL REFERENCES profile(id) ON DELETE CASCADE,
        event_key text NOT NULL,
        PRIMARY KEY (profile_id, event_key)
      )
    `);
    this.timer = setTimeout(() => void this.run(), INTERVAL).unref();
  }

  onModuleDestroy() {
    this.stopped = true;
    clearTimeout(this.timer);
  }

  private async run() {
    try {
      await this.scan();
    } catch (error) {
      this.logger.warn('Widget alert scan failed', error);
    } finally {
      if (!this.stopped) this.timer = setTimeout(() => void this.run(), INTERVAL).unref();
    }
  }

  private async scan() {
    const prices = new Map<string, ReturnType<TokenPulse['forPoolOrToken']>>();
    const headlines = new Map<string, ReturnType<NewsFlashService['getFlash']>>();
    let cursor = '00000000-0000-0000-0000-000000000000';

    while (!this.stopped) {
      const panels = await this.db.getRepository(Dashboard).createQueryBuilder('panel')
        .addSelect('panel.ownerHash')
        .where('panel.id > :cursor', { cursor })
        .andWhere('EXISTS (SELECT 1 FROM device_fcm_token t WHERE t.profile_id::text = panel."ownerHash")')
        .andWhere(`EXISTS (
          SELECT 1 FROM jsonb_array_elements(CASE WHEN jsonb_typeof(panel.spec->'charts') = 'array'
            THEN panel.spec->'charts' ELSE '[]'::jsonb END) AS chart
          WHERE chart->>'visualization' IN (:...scenes)
        )`, { scenes: ALERT_SCENES })
        .orderBy('panel.id', 'ASC')
        .take(50)
        .getMany();
      if (!panels.length) return;
      cursor = panels[panels.length - 1].id;
      const ownerIds = [...new Set(panels.map(p => p.ownerHash))];
      const prefRows: Array<{ profileId: string; priceTargets: boolean; newsFlash: boolean; tokenMoves: boolean }> =
        ownerIds.length
          ? await this.db.query(
              `SELECT profile_id::text AS "profileId", price_targets AS "priceTargets",
                      news_flash AS "newsFlash", token_moves AS "tokenMoves"
               FROM notification_preferences
               WHERE profile_id::text = ANY($1::text[])`,
              [ownerIds],
            )
          : [];
      const prefsByOwner = new Map(prefRows.map(r => [r.profileId, r]));
      for (const panel of panels) {
        const prefs = prefsByOwner.get(panel.ownerHash) ?? ALL_ENABLED;
        if (!prefs.priceTargets && !prefs.newsFlash && !prefs.tokenMoves) continue;
        for (const chart of panel.spec.charts ?? []) {
          if (this.stopped) return;
          try {
            await this.inspectChart(panel, chart, prices, headlines, prefs);
          } catch (error) {
            this.logger.debug(`Widget alert skipped for panel ${panel.id}`, error);
          }
        }
      }
    }
  }

  private async inspectChart(
    panel: Dashboard,
    chart: Chart,
    prices: Map<string, ReturnType<TokenPulse['forPoolOrToken']>>,
    headlines: Map<string, ReturnType<NewsFlashService['getFlash']>>,
    prefs: AlertFlags = ALL_ENABLED,
  ) {
    const id = chart.visualization ?? '';
    if (id === 'shopping-cart-v1') {
      if (!prefs.priceTargets) return;
      const goals = (chart.customTokens ?? []).slice(0, 6).filter(t =>
        ADDRESS.test(t.mint) && Number(t.targetUsd) > 0 && Number(t.budgetUsdc) > 0);
      if (!goals.length) return;
      const { items } = await this.pulse.cartPrices(goals.map(t => t.mint));
      for (const item of items) {
        const goal = goals.find(t => t.mint === item.mint)!;
        if (!item.priceUsd || item.priceUsd > Number(goal.targetUsd)) continue;
        await this.deliver(panel, 'widget_target', [panel.id, id, item.mint, goal.targetUsd].join(':'),
          String(item.symbol || item.mint.slice(0, 6)).slice(0, 16) + ' · Target reached',
          'Price $' + item.priceUsd + ' · Review your cart in PlotRelay.');
      }
      return;
    }
    const mint = chart.customTokens?.[0]?.mint || chart.tokenMint;
    if (id === 'news-flash-v1') {
      if (!prefs.newsFlash) return;
      const params = mint && ADDRESS.test(mint) ? { mint }
        : chart.portfolioWallet && ADDRESS.test(chart.portfolioWallet) ? { wallet: chart.portfolioWallet }
        : { coinId: 'solana' };
      const source = JSON.stringify(params);
      if (!headlines.has(source)) headlines.set(source, this.news.getFlash(params));
      const headline = await headlines.get(source)!;
      const age = Date.now() - Date.parse(headline.postedAt ?? '');
      if (!headline.articleUrl || !(age >= 0 && age <= 6 * 60 * 60_000)) return;
      return this.deliver(panel, 'widget_news', headline.articleUrl, `${headline.tokenSymbol} · Market news`,
        headline.headlineText.replace(/\s+/g, ' ').trim());
    }
    const isTarget = PRICE_TARGETS.has(id);
    if (!isTarget && !SINGLE_TOKEN.has(id)) return;
    if (isTarget ? !prefs.priceTargets : !prefs.tokenMoves) return;
    const address = mint || chart.pool;
    if (!address || !ADDRESS.test(address)) return;
    const { entryPriceUsd, targetPct, targetDays, createdAtMs } = chart;
    if (isTarget && (!entryPriceUsd || entryPriceUsd <= 0 || !targetPct || !targetDays || !createdAtMs ||
      createdAtMs > Date.now() || Date.now() >= createdAtMs + targetDays * DAY)) return;

    if (!prices.has(address)) prices.set(address, this.pulse.forPoolOrToken(address, '1H'));
    const pulse = await prices.get(address)!;
    if (isTarget && entryPriceUsd && targetPct && targetDays && createdAtMs) {
      const price = pulse.referencePriceUsd || pulse.poolPriceUsd;
      if (!price || Date.now() >= createdAtMs + targetDays * DAY) return;
      const target = entryPriceUsd + entryPriceUsd * targetPct / 100;
      if (targetPct > 0 ? price < target : price > target) return;
      return this.deliver(panel, 'widget_target', [panel.id, address, entryPriceUsd, targetPct, targetDays, createdAtMs].join(':'),
        `${pulse.tokenSymbol} · Target hit`, `Your ${targetPct > 0 ? '+' : ''}${targetPct}% price target was reached.`);
    }
    const pct = pulse.h24ChangePct;
    if (pct == null || !Number.isFinite(pct) || Math.abs(pct) < 10) return;
    const utcDay = new Date().toISOString().slice(0, 10);
    return this.deliver(panel, 'widget_token', `${address}:${utcDay}`, `${pulse.tokenSymbol} · Price move`,
      `${pct > 0 ? '+' : ''}${pct.toFixed(1)}% over the last 24 hours.`);
  }

  private async deliver(panel: Dashboard, type: string, identity: string, title: string, body: string) {
    const key = createHash('sha256').update(`${type}:${identity}`).digest('hex');
    const claimed = await this.db.query(
      'INSERT INTO widget_push_event (profile_id, event_key) VALUES ($1, $2) ON CONFLICT DO NOTHING RETURNING event_key',
      [panel.ownerHash, key],
    );
    if (!claimed.length) return;

    try {
      const result = await this.push.sendToProfile(panel.ownerHash, title, body, { panelId: panel.id, type });
      if (result.sent > 0) return;
    } catch (error) {
      // Delivery may already have reached a device. Keep the claim to prevent duplicate alerts.
      this.logger.warn(`FCM returned an uncertain outcome for ${type}`, error);
      return;
    }
    await this.db.query('DELETE FROM widget_push_event WHERE profile_id = $1 AND event_key = $2', [panel.ownerHash, key]);
  }
}
