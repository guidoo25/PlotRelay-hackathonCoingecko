import { existsSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { Injectable, Logger, OnModuleInit } from '@nestjs/common';
import { cert, getApps, initializeApp } from 'firebase-admin/app';
import { getMessaging, type Messaging } from 'firebase-admin/messaging';
import { DataSource } from 'typeorm';
import { VISUALIZATIONS_SEED } from '../visualizations/visualizations.seed';

const INVALID_TOKEN_CODES = new Set([
  'messaging/registration-token-not-registered',
  'messaging/invalid-registration-token',
]);
const PRICE_TARGET_IDS = new Set([
  'price-target-ascent-v1',
  'price-target-darkroom-v1',
  'shopping-cart-v1',
]);
const SINGLE_TOKEN_IDS = new Set(
  VISUALIZATIONS_SEED.filter((item) => item.scope === 'single_token').map((item) => item.id),
);

export type NotificationPreferences = {
  general: boolean;
  priceTargets: boolean;
  newsFlash: boolean;
  tokenMoves: boolean;
  counts: {
    general: number;
    priceTargets: number;
    newsFlash: number;
    tokenMoves: number;
  };
};

export type NotificationPreferencePatch = {
  general?: boolean;
  priceTargets?: boolean;
  newsFlash?: boolean;
  tokenMoves?: boolean;
};

@Injectable()
export class NotificationsService implements OnModuleInit {
  private readonly logger = new Logger(NotificationsService.name);
  private messaging: Messaging | null = null;

  constructor(private readonly db: DataSource) { }

  get enabled(): boolean {
    return this.messaging !== null;
  }

  async onModuleInit() {
    await this.db.query(`
      CREATE TABLE IF NOT EXISTS device_fcm_token (
        token text PRIMARY KEY,
        profile_id uuid REFERENCES profile(id) ON DELETE CASCADE,
        platform text NOT NULL DEFAULT 'android',
        updated_at timestamptz NOT NULL DEFAULT now()
      );
    `);
    await this.db.query(`
      CREATE TABLE IF NOT EXISTS notification_preferences (
        profile_id uuid PRIMARY KEY REFERENCES profile(id) ON DELETE CASCADE,
        general boolean NOT NULL DEFAULT true,
        price_targets boolean NOT NULL DEFAULT true,
        news_flash boolean NOT NULL DEFAULT true,
        token_moves boolean NOT NULL DEFAULT true,
        updated_at timestamptz NOT NULL DEFAULT now()
      );
    `);

    const candidates = [
      process.env.FIREBASE_SERVICE_ACCOUNT_PATH,
      join(process.cwd(), 'firebase-adminsdk.json'),
      join(__dirname, '../../firebase-adminsdk.json'),
    ].filter((p): p is string => Boolean(p));

    const keyPath = candidates.find((p) => existsSync(p));
    if (!keyPath) {
      this.logger.warn('Firebase service account key not found; FCM push disabled.');
      return;
    }

    try {
      const serviceAccount = JSON.parse(readFileSync(keyPath, 'utf8'));
      const app =
        getApps().length > 0
          ? getApps()[0]
          : initializeApp({
            credential: cert(serviceAccount),
          });
      this.messaging = getMessaging(app);
      this.logger.log(`Firebase Admin initialized from ${keyPath}`);
    } catch (error) {
      this.logger.error('Failed to initialize Firebase Admin', error);
    }
  }

  async registerToken(profileId: string | null, token: string, platform = 'android') {
    await this.db.query(
      `INSERT INTO device_fcm_token (token, profile_id, platform, updated_at)
       VALUES ($1, $2, $3, now())
       ON CONFLICT (token) DO UPDATE
         SET profile_id = COALESCE(EXCLUDED.profile_id, device_fcm_token.profile_id),
             platform = EXCLUDED.platform,
             updated_at = now()`,
      [token, profileId, platform],
    );
    return { registered: true };
  }

  async unregisterToken(profileId: string, token: string) {
    await this.db.query('DELETE FROM device_fcm_token WHERE profile_id = $1 AND token = $2', [profileId, token]);
    return { ok: true };
  }

  async allRegisteredTokens(respectGeneralPreference = false): Promise<string[]> {
    const query = respectGeneralPreference
      ? `SELECT t.token
         FROM device_fcm_token t
         LEFT JOIN notification_preferences np ON np.profile_id = t.profile_id
         WHERE COALESCE(np.general, true) = true
         ORDER BY t.updated_at DESC`
      : 'SELECT token FROM device_fcm_token ORDER BY updated_at DESC';
    const rows: Array<{ token: string }> = await this.db.query(query);
    return rows.map((r) => r.token);
  }

  private preferenceColumnForType(type?: string): 'general' | 'price_targets' | 'news_flash' | 'token_moves' {
    if (type === 'widget_target') return 'price_targets';
    if (type === 'widget_news') return 'news_flash';
    if (type === 'widget_token') return 'token_moves';
    return 'general';
  }

  async isTypeEnabledForProfile(profileId: string, type?: string): Promise<boolean> {
    if (!this.db?.query) return true;
    const col = this.preferenceColumnForType(type);
    const [row]: Array<{ enabled: boolean }> = await this.db.query(
      `SELECT ${col} AS enabled FROM notification_preferences WHERE profile_id = $1`,
      [profileId],
    );
    return row ? Boolean(row.enabled) : true;
  }

  async getPreferences(profileId: string): Promise<NotificationPreferences> {
    const [pref] = await this.db.query(
      `SELECT general, price_targets AS "priceTargets", news_flash AS "newsFlash", token_moves AS "tokenMoves"
       FROM notification_preferences
       WHERE profile_id = $1`,
      [profileId],
    );
    const dashboards: Array<{ spec?: { charts?: Array<{ visualization?: string }> } }> = await this.db.query(
      'SELECT spec FROM dashboard WHERE "ownerHash" = $1',
      [profileId],
    );
    let priceTargets = 0;
    let newsFlash = 0;
    let tokenMoves = 0;
    for (const panel of dashboards) {
      for (const chart of panel.spec?.charts ?? []) {
        const viz = chart?.visualization ?? '';
        if (PRICE_TARGET_IDS.has(viz)) priceTargets += 1;
        else if (viz === 'news-flash-v1') newsFlash += 1;
        else if (SINGLE_TOKEN_IDS.has(viz)) tokenMoves += 1;
      }
    }
    return {
      general: pref?.general ?? true,
      priceTargets: pref?.priceTargets ?? true,
      newsFlash: pref?.newsFlash ?? true,
      tokenMoves: pref?.tokenMoves ?? true,
      counts: {
        general: dashboards.length,
        priceTargets,
        newsFlash,
        tokenMoves,
      },
    };
  }

  async updatePreferences(profileId: string, patch: NotificationPreferencePatch): Promise<NotificationPreferences> {
    const current = await this.getPreferences(profileId);
    const next = {
      general: patch.general ?? current.general,
      priceTargets: patch.priceTargets ?? current.priceTargets,
      newsFlash: patch.newsFlash ?? current.newsFlash,
      tokenMoves: patch.tokenMoves ?? current.tokenMoves,
    };
    await this.db.query(
      `INSERT INTO notification_preferences (profile_id, general, price_targets, news_flash, token_moves, updated_at)
       VALUES ($1, $2, $3, $4, $5, now())
       ON CONFLICT (profile_id) DO UPDATE
         SET general = EXCLUDED.general,
             price_targets = EXCLUDED.price_targets,
             news_flash = EXCLUDED.news_flash,
             token_moves = EXCLUDED.token_moves,
             updated_at = now()`,
      [profileId, next.general, next.priceTargets, next.newsFlash, next.tokenMoves],
    );
    return {
      ...next,
      counts: current.counts,
    };
  }

  async sendToTokens(
    tokens: string[],
    title: string,
    body: string,
    data: Record<string, string> = {},
  ) {
    const unique = Array.from(new Set(tokens.filter(Boolean)));
    if (!this.messaging || unique.length === 0) {
      return { sent: 0, failed: 0, total: unique.length, enabled: Boolean(this.messaging) };
    }

    const announcement = data.type === 'info' && !data.panelId;
    let sent = 0;
    let failed = 0;
    const stale: string[] = [];

    for (let i = 0; i < unique.length; i += 500) {
      const batch = unique.slice(i, i + 500);
      const response = await this.messaging.sendEachForMulticast({
        tokens: batch,
        // Data-only announcements go through the app service even in the background.
        ...(announcement
          ? { data: { type: 'info', title, body } }
          : { notification: { title, body }, data }),
        android: {
          priority: 'high',
          ...(announcement ? {} : {
            notification: { channelId: 'plotrelay_updates' },
          }),
        },
      });
      sent += response.successCount;
      failed += response.failureCount;
      response.responses.forEach((res, idx) => {
        if (!res.success && res.error && INVALID_TOKEN_CODES.has(res.error.code)) {
          stale.push(batch[idx]);
        }
      });
    }

    if (stale.length > 0) {
      await this.db.query('DELETE FROM device_fcm_token WHERE token = ANY($1::text[])', [stale]);
    }

    return { sent, failed, total: unique.length, cleaned: stale.length, enabled: true };
  }

  async sendToAll(title: string, body: string, data: Record<string, string> = {}) {
    const tokens = await this.allRegisteredTokens(true);
    return this.sendToTokens(tokens, title, body, data);
  }

  async sendToProfile(
    profileId: string,
    title: string,
    body: string,
    data: Record<string, string> = {},
  ) {
    if (!(await this.isTypeEnabledForProfile(profileId, data.type))) {
      return { sent: 0, failed: 0, total: 0, skipped: true, enabled: Boolean(this.messaging) };
    }
    const rows: Array<{ token: string }> = await this.db.query(
      'SELECT token FROM device_fcm_token WHERE profile_id = $1',
      [profileId],
    );
    return this.sendToTokens(
      rows.map((r) => r.token),
      title,
      body,
      data,
    );
  }
}
