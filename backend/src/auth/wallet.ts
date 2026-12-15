import { BadRequestException, Body, CanActivate, Controller, Delete, ExecutionContext, Headers, Injectable, OnModuleInit, Post, UnauthorizedException } from '@nestjs/common';
import { IsOptional, IsString, IsUUID, Matches } from 'class-validator';
import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { canonicalWallet, signedBy } from './signatures';
import { DataSource, EntityManager } from 'typeorm';

const REAL_WALLET_SQL = "wallet ~ '^([1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$'";
const PROFILE_COLUMNS = `id, wallet, name, bio, avatar_url AS "avatarUrl", is_guest AS "isGuest", (is_guest = false AND ${REAL_WALLET_SQL}) AS verified`;

class ChallengeInput {
  @Matches(/^(?:[1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$/) wallet!: string;
}
class DeviceAuthInput {
  @IsString()
  @Matches(/^[A-Za-z0-9_-]{32,128}$/)
  deviceSecret!: string;
}
class Proof {
  @IsUUID() challengeId!: string;
  @Matches(/^(?:[A-Za-z0-9+/]{86}==|0x[0-9a-fA-F]{130})$/) signature!: string;
  @IsOptional()
  @IsString()
  @Matches(/^[A-Za-z0-9_-]{32,128}$/)
  deviceSecret?: string;
}
function digest(token: string) { return createHash('sha256').update(token).digest('hex'); }

@Injectable()
export class WalletAuth implements OnModuleInit {
  constructor(private readonly db: DataSource) { }
  async onModuleInit() {
    await this.db.query(
      'CREATE TABLE IF NOT EXISTS guest_session (digest text PRIMARY KEY, created_at timestamptz NOT NULL DEFAULT now(), expires timestamptz NOT NULL)',
    );
    const cols = await this.db.query(
      `SELECT column_name, is_nullable
       FROM information_schema.columns
       WHERE table_schema = 'public' AND table_name = 'profile'`,
    );
    const byName = new Map<string, string>(
      cols.map((c: { column_name: string; is_nullable: string }) => [c.column_name, c.is_nullable]),
    );
    if (byName.get('wallet') === 'NO') {
      await this.db.query('ALTER TABLE profile ALTER COLUMN wallet DROP NOT NULL');
    }
    if (!byName.has('device_key_hash')) {
      await this.db.query('ALTER TABLE profile ADD COLUMN IF NOT EXISTS device_key_hash text UNIQUE');
    }
    if (!byName.has('is_guest')) {
      await this.db.query('ALTER TABLE profile ADD COLUMN IF NOT EXISTS is_guest boolean NOT NULL DEFAULT false');
    }
    if (!byName.has('avatar_url')) {
      await this.db.query("ALTER TABLE profile ADD COLUMN IF NOT EXISTS avatar_url text NOT NULL DEFAULT ''");
    }
  }
  async issueGuestToken() {
    const token = randomBytes(32).toString('hex');
    const expires = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);
    await this.db.query('INSERT INTO guest_session(digest, expires) VALUES ($1, $2)', [digest(token), expires]);
    return { token, guest: true, expires };
  }
  async deviceSession(deviceSecret: string) {
    const deviceHash = digest(deviceSecret);
    return this.db.transaction(async (tx) => {
      let [profile] = await tx.query(
        `SELECT ${PROFILE_COLUMNS} FROM profile WHERE device_key_hash = $1 FOR UPDATE`,
        [deviceHash],
      );
      if (!profile) {
        [profile] = await tx.query(
          `INSERT INTO profile(wallet, device_key_hash, is_guest, name)
           VALUES (NULL, $1, true, $2)
           ON CONFLICT(device_key_hash) DO UPDATE SET is_guest = profile.is_guest
           RETURNING ${PROFILE_COLUMNS}`,
          [deviceHash, `Guest · ${deviceHash.slice(0, 4)}`],
        );
      }
      const token = randomBytes(32).toString('hex');
      await tx.query("INSERT INTO wallet_session VALUES ($1, $2, now() + interval '7 days')", [
        digest(token),
        profile.id,
      ]);
      return { token, profile };
    });
  }
  private async findGuestProfileForVerify(
    tx: EntityManager,
    deviceSecret?: string,
    authHeader?: string,
  ): Promise<{ id: string } | null> {
    if (deviceSecret) {
      const [byDevice] = await tx.query(
        'SELECT id FROM profile WHERE device_key_hash = $1 AND is_guest = true AND wallet IS NULL FOR UPDATE',
        [digest(deviceSecret)],
      );
      if (byDevice) return byDevice;
    }
    const bearer = authHeader?.match(/^Bearer ([a-f0-9]{64})$/)?.[1];
    if (bearer) {
      const [bySession] = await tx.query(
        `SELECT p.id FROM wallet_session ws
         JOIN profile p ON p.id = ws.profile_id
         WHERE ws.digest = $1 AND ws.expires > now() AND p.is_guest = true AND p.wallet IS NULL
         FOR UPDATE`,
        [digest(bearer)],
      );
      if (bySession) return bySession;
    }
    return null;
  }
  private async mergeGuestIntoProfile(tx: EntityManager, guestId: string, targetId: string) {
    if (guestId === targetId) return;
    await tx.query('UPDATE dashboard SET "ownerHash" = $1 WHERE "ownerHash" = $2', [targetId, guestId]);
    await tx.query(
      'INSERT INTO reaction(panel, actor, kind) SELECT panel, $1, kind FROM reaction WHERE actor = $2 ON CONFLICT DO NOTHING',
      [targetId, guestId],
    );
    await tx.query('DELETE FROM reaction WHERE actor = $1', [guestId]);
    await tx.query('UPDATE panel_comment SET actor = $1 WHERE actor = $2', [targetId, guestId]);
    await tx.query(
      'INSERT INTO following(actor, target) SELECT $1, target FROM following WHERE actor = $2 AND target <> $1 ON CONFLICT DO NOTHING',
      [targetId, guestId],
    );
    await tx.query(
      'INSERT INTO following(actor, target) SELECT actor, $1 FROM following WHERE target = $2 AND actor <> $1 ON CONFLICT DO NOTHING',
      [targetId, guestId],
    );
    await tx.query('DELETE FROM following WHERE actor = $1 OR target = $1', [guestId]);
    await tx.query('UPDATE goal_challenge SET creator_id = $1 WHERE creator_id = $2', [targetId, guestId]);
    await tx.query(
      `DELETE FROM challenge_participant
       WHERE profile_id = $2
         AND challenge_id IN (SELECT challenge_id FROM challenge_participant WHERE profile_id = $1)`,
      [targetId, guestId],
    );
    await tx.query('UPDATE challenge_participant SET profile_id = $1 WHERE profile_id = $2', [targetId, guestId]);
    await tx.query('UPDATE token_perk SET creator_id = $1 WHERE creator_id = $2', [targetId, guestId]);
    await tx.query('UPDATE payment_order SET creator_id = $1 WHERE creator_id = $2', [targetId, guestId]);
    await tx.query('UPDATE payment_swap SET actor_id = $1 WHERE actor_id = $2', [targetId, guestId]);
    await tx.query(
      `INSERT INTO notification_preferences(profile_id, general, price_targets, news_flash, token_moves)
       SELECT $1, general, price_targets, news_flash, token_moves
       FROM notification_preferences WHERE profile_id = $2
       ON CONFLICT (profile_id) DO NOTHING`,
      [targetId, guestId],
    );
    await tx.query('DELETE FROM wallet_session WHERE profile_id = $1', [guestId]);
    await tx.query('DELETE FROM profile WHERE id = $1', [guestId]);
  }
  async challenge(wallet: string) {
    wallet = canonicalWallet(wallet);
    const id = randomUUID();
    const expires = new Date(Date.now() + 300000);
    const message = [process.env.AUTH_DOMAIN || 'localhost', 'Sign in to PlotRelay', wallet, 'Nonce: ' + id, 'Expires: ' + expires.toISOString()].join('\n');
    await this.db.query('INSERT INTO wallet_challenge VALUES ($1,$2,$3,$4)', [id, wallet, message, expires]);
    return { challengeId: id, message, expires };
  }
  async verify(input: Proof, authHeader?: string) {
    return this.db.transaction(async tx => {
      const [challenge] = await tx.query('SELECT * FROM wallet_challenge WHERE id=$1 AND expires>now() FOR UPDATE', [input.challengeId]);
      if (!challenge) throw new UnauthorizedException();
      if (!signedBy(challenge.wallet, challenge.message, input.signature)) throw new UnauthorizedException();
      await tx.query('DELETE FROM wallet_challenge WHERE id=$1', [input.challengeId]);
      const guestProfile = await this.findGuestProfileForVerify(tx, input.deviceSecret, authHeader);
      let [profile] = await tx.query(
        `SELECT ${PROFILE_COLUMNS} FROM profile WHERE wallet = $1 FOR UPDATE`,
        [challenge.wallet],
      );
      if (!profile && guestProfile) {
        [profile] = await tx.query(
          `UPDATE profile
           SET wallet = $1,
               is_guest = false,
               device_key_hash = NULL,
               name = CASE WHEN name LIKE 'Guest · %' THEN $2 ELSE name END
           WHERE id = $3
           RETURNING ${PROFILE_COLUMNS}`,
          [challenge.wallet, challenge.wallet.slice(0, 8), guestProfile.id],
        );
      } else {
        if (!profile) {
          [profile] = await tx.query(
            `INSERT INTO profile(wallet,name,is_guest)
             VALUES ($1,$2,false)
             ON CONFLICT(wallet) DO UPDATE SET wallet=excluded.wallet, is_guest=false
             RETURNING ${PROFILE_COLUMNS}`,
            [challenge.wallet, challenge.wallet.slice(0, 8)],
          );
        }
        if (guestProfile && guestProfile.id !== profile.id) {
          await this.mergeGuestIntoProfile(tx, guestProfile.id, profile.id);
        }
      }
      const token = randomBytes(32).toString('hex');
      await tx.query("INSERT INTO wallet_session VALUES ($1,$2,now()+interval '7 days')", [digest(token), profile.id]);
      return { token, profile };
    });
  }
  private credential(header?: string) {
    const token = header?.match(/^Bearer ([a-f0-9]{64})$/)?.[1];
    if (!token) throw new UnauthorizedException();
    return digest(token);
  }
  async owner(header?: string): Promise<string> {
    const [session] = await this.db.query('SELECT profile_id FROM wallet_session WHERE digest=$1 AND expires>now()', [this.credential(header)]);
    if (!session) throw new UnauthorizedException();
    return session.profile_id;
  }
  async optionalOwner(header?: string): Promise<string | null> {
    if (!header) return null;
    const tokenDigest = this.credential(header);
    const [wallet] = await this.db.query(
      'SELECT profile_id FROM wallet_session WHERE digest=$1 AND expires>now()',
      [tokenDigest],
    );
    if (wallet) return wallet.profile_id;
    const [guest] = await this.db.query(
      'SELECT 1 FROM guest_session WHERE digest=$1 AND expires>now()',
      [tokenDigest],
    );
    if (guest) return null;
    throw new UnauthorizedException();
  }
  async requireAnySession(header?: string): Promise<void> {
    const tokenDigest = this.credential(header);
    const [row] = await this.db.query(
      `SELECT 1 FROM wallet_session WHERE digest=$1 AND expires>now()
       UNION ALL
       SELECT 1 FROM guest_session WHERE digest=$1 AND expires>now()
       LIMIT 1`,
      [tokenDigest],
    );
    if (!row) throw new UnauthorizedException();
  }
  async logout(header?: string) {
    const tokenDigest = this.credential(header);
    await Promise.all([
      this.db.query('DELETE FROM wallet_session WHERE digest=$1', [tokenDigest]),
      this.db.query('DELETE FROM guest_session WHERE digest=$1', [tokenDigest]),
    ]);
  }
}

@Injectable()
export class MarketAuthGuard implements CanActivate {
  constructor(private readonly auth: WalletAuth) { }

  async canActivate(context: ExecutionContext): Promise<boolean> {
    const req = context.switchToHttp().getRequest<{ headers?: { authorization?: string } }>();
    await this.auth.requireAnySession(req?.headers?.authorization);
    return true;
  }
}

@Controller('auth')
export class WalletController {
  constructor(private readonly auth: WalletAuth) { }
  @Post('challenge') challenge(@Body() input: ChallengeInput) { return this.auth.challenge(input.wallet); }
  @Post('verify') verify(@Body() input: Proof, @Headers('authorization') header?: string) { return this.auth.verify(input, header); }
  @Post('device') device(@Body() input: DeviceAuthInput) { return this.auth.deviceSession(input.deviceSecret); }
  @Post('guest') guest() { return this.auth.issueGuestToken(); }
  @Delete('session') logout(@Headers('authorization') header?: string) { return this.auth.logout(header); }
}
