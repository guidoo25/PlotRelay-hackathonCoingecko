import { existsSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { Injectable, Logger, OnModuleInit } from '@nestjs/common';
import { cert, getApps, initializeApp } from 'firebase-admin/app';
import { getMessaging, type Messaging } from 'firebase-admin/messaging';
import { DataSource } from 'typeorm';

const INVALID_TOKEN_CODES = new Set([
  'messaging/registration-token-not-registered',
  'messaging/invalid-registration-token',
]);

@Injectable()
export class NotificationsService implements OnModuleInit {
  private readonly logger = new Logger(NotificationsService.name);
  private messaging: Messaging | null = null;

  constructor(private readonly db: DataSource) {}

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

  async allRegisteredTokens(): Promise<string[]> {
    const rows: Array<{ token: string }> = await this.db.query(
      'SELECT token FROM device_fcm_token ORDER BY updated_at DESC',
    );
    return rows.map((r) => r.token);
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
    const tokens = await this.allRegisteredTokens();
    return this.sendToTokens(tokens, title, body, data);
  }

  async sendToProfile(
    profileId: string,
    title: string,
    body: string,
    data: Record<string, string> = {},
  ) {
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
