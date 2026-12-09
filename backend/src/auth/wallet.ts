import { BadRequestException, Body, CanActivate, Controller, Delete, ExecutionContext, Headers, Injectable, OnModuleInit, Post, UnauthorizedException } from '@nestjs/common';
import { IsUUID, Matches } from 'class-validator';
import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { canonicalWallet, signedBy } from './signatures';
import { DataSource } from 'typeorm';

class ChallengeInput {
  @Matches(/^(?:[1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$/) wallet!: string;
}
class Proof {
  @IsUUID() challengeId!: string;
  @Matches(/^(?:[A-Za-z0-9+/]{86}==|0x[0-9a-fA-F]{130})$/) signature!: string;
}
function digest(token: string) { return createHash('sha256').update(token).digest('hex'); }

@Injectable()
export class WalletAuth implements OnModuleInit {
  constructor(private readonly db: DataSource) {}
  async onModuleInit() {
    await this.db.query(
      'CREATE TABLE IF NOT EXISTS guest_session (digest text PRIMARY KEY, created_at timestamptz NOT NULL DEFAULT now(), expires timestamptz NOT NULL)',
    );
  }
  async issueGuestToken() {
    const token = randomBytes(32).toString('hex');
    const expires = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);
    await this.db.query('INSERT INTO guest_session(digest, expires) VALUES ($1, $2)', [digest(token), expires]);
    return { token, guest: true, expires };
  }
  async challenge(wallet: string) {
    wallet = canonicalWallet(wallet);
    const id = randomUUID();
    const expires = new Date(Date.now() + 300000);
    const message = [process.env.AUTH_DOMAIN || 'localhost', 'Sign in to PlotRelay', wallet, 'Nonce: '+id, 'Expires: '+expires.toISOString()].join('\n');
    await this.db.query('INSERT INTO wallet_challenge VALUES ($1,$2,$3,$4)', [id,wallet,message,expires]);
    return { challengeId: id, message, expires };
  }
  async verify(input: Proof) {
    return this.db.transaction(async tx => {
      const [challenge] = await tx.query('SELECT * FROM wallet_challenge WHERE id=$1 AND expires>now() FOR UPDATE',[input.challengeId]);
      if (!challenge) throw new UnauthorizedException();
      if (!signedBy(challenge.wallet, challenge.message, input.signature)) throw new UnauthorizedException();
      await tx.query('DELETE FROM wallet_challenge WHERE id=$1',[input.challengeId]);
      const [profile] = await tx.query('INSERT INTO profile(wallet,name) VALUES ($1,$2) ON CONFLICT(wallet) DO UPDATE SET wallet=excluded.wallet RETURNING *',[challenge.wallet,challenge.wallet.slice(0,8)]);
      const token = randomBytes(32).toString('hex');
      await tx.query("INSERT INTO wallet_session VALUES ($1,$2,now()+interval '7 days')",[digest(token),profile.id]);
      return { token, profile };
    });
  }
  private credential(header?: string) {
    const token = header?.match(/^Bearer ([a-f0-9]{64})$/)?.[1];
    if (!token) throw new UnauthorizedException();
    return digest(token);
  }
  async owner(header?: string): Promise<string> {
    const [session] = await this.db.query('SELECT profile_id FROM wallet_session WHERE digest=$1 AND expires>now()',[this.credential(header)]);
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
  constructor(private readonly auth: WalletAuth) {}

  async canActivate(context: ExecutionContext): Promise<boolean> {
    const req = context.switchToHttp().getRequest<{ headers?: { authorization?: string } }>();
    await this.auth.requireAnySession(req?.headers?.authorization);
    return true;
  }
}

@Controller('auth')
export class WalletController {
  constructor(private readonly auth: WalletAuth) {}
  @Post('challenge') challenge(@Body() input: ChallengeInput) { return this.auth.challenge(input.wallet); }
  @Post('verify') verify(@Body() input: Proof) { return this.auth.verify(input); }
  @Post('guest') guest() { return this.auth.issueGuestToken(); }
  @Delete('session') logout(@Headers('authorization') header?: string) { return this.auth.logout(header); }
}
