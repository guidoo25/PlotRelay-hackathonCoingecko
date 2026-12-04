import { BadGatewayException, BadRequestException, ConflictException, Injectable, NotFoundException } from '@nestjs/common';
import { DataSource, EntityManager } from 'typeorm';
import { CoinGeckoClient } from '../market/coingecko.client';
import {
  ChallengeBrowse, ChallengeCheckin, ChallengeLeaderboard, ChallengePage,
  CreateChallenge, JoinChallenge, TrackHoldings, TrackedHolding, RefreshValuation,
} from './challenge.dto';

interface PoolPrice {
  id: string;
  attributes?: { base_token_price_usd?: string | number | null };
}

const challengeColumns = `c.id, c.title, c.description,
  c.target_amount_usd::float8 AS "targetAmountUsd", 'USD' AS currency,
  'participant_specific' AS "valuationSource", c.product_url AS "productUrl",
  c.ends_at AS "endsAt", c.closed_at AS "closedAt", c.created_at AS "createdAt",
  CASE WHEN c.closed_at IS NOT NULL OR c.ends_at <= now() THEN 'closed' ELSE 'active' END AS status,
  json_build_object('id', author.id, 'name', author.name) AS creator,
  (SELECT count(*)::int FROM challenge_participant WHERE challenge_id=c.id) AS "participantCount"`;

const participantColumns = `p.id, p.challenge_id AS "challengeId", p.dashboard_id AS "dashboardId",
  json_build_object('id', author.id, 'name', author.name) AS participant,
  p.initial_capital_usd::float8 AS "initialCapitalUsd",
  p.current_balance_usd::float8 AS "currentBalanceUsd",
  p.net_contributions_usd::float8 AS "netContributionsUsd",
  (p.current_balance_usd-p.initial_capital_usd-p.net_contributions_usd)::float8 AS "profitLossUsd",
  LEAST(100, p.current_balance_usd/c.target_amount_usd*100)::float8 AS "progressPercent",
  GREATEST(0, c.target_amount_usd-p.current_balance_usd)::float8 AS "remainingUsd",
  (p.current_balance_usd >= c.target_amount_usd) AS "goalReached",
  p.valuation_source AS "valuationSource", 'user_entered' AS "holdingsSource",
  p.tracked_holdings AS holdings, p.priced_at AS "pricedAt",
  p.joined_at AS "joinedAt", p.updated_at AS "updatedAt"`;

const checkinColumns = `id, participant_id AS "participantId", idempotency_key AS "idempotencyKey",
  balance_usd::float8 AS "currentBalanceUsd", net_contributions_usd::float8 AS "netContributionsUsd",
  valuation_source AS "valuationSource", market_prices AS "marketPrices", priced_at AS "pricedAt",
  note, created_at AS "createdAt"`;

@Injectable()
export class ChallengesService {
  constructor(private readonly db: DataSource, private readonly market: CoinGeckoClient) {}

  async create(input: CreateChallenge, actor: string) {
    if (input.endsAt && new Date(input.endsAt).getTime() <= Date.now()) {
      throw new BadRequestException('The end date must be in the future');
    }
    const [row] = await this.db.query(`INSERT INTO goal_challenge
      (creator_id, title, description, target_amount_usd, product_url, ends_at)
      VALUES ($1,$2,$3,$4,$5,$6) RETURNING id`,
    [actor, input.title.trim(), input.description ?? '', input.targetAmountUsd, input.productUrl ?? null, input.endsAt ?? null]);
    return this.read(row.id);
  }

  browse(query: ChallengeBrowse, actor: string | null) {
    return this.db.query(`SELECT ${challengeColumns}
      FROM goal_challenge c JOIN profile author ON author.id=c.creator_id
      WHERE (c.title ILIKE $1 OR c.description ILIKE $1)
      AND ($2 <> 'mine' OR c.creator_id=$3 OR EXISTS (
        SELECT FROM challenge_participant WHERE challenge_id=c.id AND profile_id=$3))
      ORDER BY c.created_at DESC, c.id LIMIT 30 OFFSET $4`,
    ['%' + (query.q ?? '') + '%', query.scope ?? 'all', actor, Number(query.offset ?? 0)]);
  }

  async read(id: string) {
    const [row] = await this.db.query(`SELECT ${challengeColumns}
      FROM goal_challenge c JOIN profile author ON author.id=c.creator_id WHERE c.id=$1`, [id]);
    if (!row) throw new NotFoundException('Challenge not found');
    return row;
  }

  // The shared lock serializes closure with joins and progress updates.
  private async lockChallenge(tx: EntityManager, id: string) {
    const [row] = await tx.query(`SELECT id, closed_at, ends_at FROM goal_challenge WHERE id=$1 FOR SHARE`, [id]);
    if (!row) throw new NotFoundException('Challenge not found');
    return row;
  }

  private assertActive(row: { closed_at: Date | null; ends_at: Date | null }) {
    if (row.closed_at || (row.ends_at && new Date(row.ends_at).getTime() <= Date.now())) {
      throw new ConflictException('Challenge is closed');
    }
  }

  private async participant(tx: EntityManager, id: string, actor: string) {
    const [row] = await tx.query(`SELECT ${participantColumns}
      FROM challenge_participant p JOIN goal_challenge c ON c.id=p.challenge_id
      JOIN profile author ON author.id=p.profile_id WHERE p.challenge_id=$1 AND p.profile_id=$2`, [id, actor]);
    if (!row) throw new NotFoundException('Participant not found');
    return row;
  }

  async me(id: string, actor: string) {
    await this.read(id);
    return this.participant(this.db.manager, id, actor);
  }

  async join(id: string, actor: string, input: JoinChallenge) {
    return this.db.transaction(async tx => {
      const challenge = await this.lockChallenge(tx, id);
      const [existing] = await tx.query(`SELECT dashboard_id, initial_capital_usd FROM challenge_participant
        WHERE challenge_id=$1 AND profile_id=$2`, [id, actor]);
      if (existing) {
        if (existing.dashboard_id !== input.dashboardId || Number(existing.initial_capital_usd) !== input.initialCapitalUsd) {
          throw new ConflictException('Already joined with a different dashboard or initial capital');
        }
        return this.participant(tx, id, actor);
      }
      this.assertActive(challenge);
      const [dashboard] = await tx.query(`SELECT id FROM dashboard
        WHERE id=$1 AND "ownerHash"=$2 AND "publishedAt" IS NOT NULL FOR SHARE`, [input.dashboardId, actor]);
      if (!dashboard) throw new NotFoundException('An owned, published dashboard is required');
      await tx.query(`INSERT INTO challenge_participant
        (challenge_id, profile_id, dashboard_id, initial_capital_usd, current_balance_usd)
        VALUES ($1,$2,$3,$4,$4) ON CONFLICT (challenge_id, profile_id) DO NOTHING`,
      [id, actor, input.dashboardId, input.initialCapitalUsd]);
      // Concurrent joins must agree on the same immutable starting point.
      const participant = await this.participant(tx, id, actor);
      if (participant.dashboardId !== input.dashboardId || participant.initialCapitalUsd !== input.initialCapitalUsd) {
        throw new ConflictException('Already joined with a different dashboard or initial capital');
      }
      return participant;
    });
  }

  async checkin(id: string, actor: string, input: ChallengeCheckin) {
    return this.db.transaction(async tx => {
      const challenge = await this.lockChallenge(tx, id);
      const [participant] = await tx.query(`SELECT id, valuation_source FROM challenge_participant
        WHERE challenge_id=$1 AND profile_id=$2 FOR UPDATE`, [id, actor]);
      if (!participant) throw new NotFoundException('Join the challenge before updating progress');
      const [existing] = await tx.query(`SELECT ${checkinColumns} FROM challenge_checkin
        WHERE participant_id=$1 AND idempotency_key=$2`, [participant.id, input.idempotencyKey]);
      if (existing) {
        if (existing.valuationSource !== 'self_reported' || existing.currentBalanceUsd !== input.currentBalanceUsd ||
            existing.netContributionsUsd !== input.netContributionsUsd || existing.note !== (input.note ?? '')) {
          throw new ConflictException('Idempotency key was already used for different progress');
        }
        return existing;
      }
      this.assertActive(challenge);
      if (participant.valuation_source === 'coingecko') {
        throw new ConflictException('Refresh the CoinGecko valuation for this participant');
      }
      const [row] = await tx.query(`INSERT INTO challenge_checkin
        (participant_id, idempotency_key, balance_usd, net_contributions_usd, note)
        VALUES ($1,$2,$3,$4,$5) RETURNING ${checkinColumns}`,
      [participant.id, input.idempotencyKey, input.currentBalanceUsd, input.netContributionsUsd, input.note ?? '']);
      await tx.query(`UPDATE challenge_participant SET current_balance_usd=$2,
        net_contributions_usd=$3, updated_at=clock_timestamp() WHERE id=$1`,
      [participant.id, input.currentBalanceUsd, input.netContributionsUsd]);
      return row;
    });
  }

  track(id: string, actor: string, input: TrackHoldings) {
    return this.value(id, actor, input.idempotencyKey, input.holdings);
  }

  refresh(id: string, actor: string, input: RefreshValuation) {
    return this.value(id, actor, input.idempotencyKey);
  }

  private async value(id: string, actor: string, key: string, input?: TrackedHolding[]) {
    return this.db.transaction(async tx => {
      const challenge = await this.lockChallenge(tx, id);
      const [participant] = await tx.query(`SELECT id, dashboard_id, tracked_holdings, net_contributions_usd
        FROM challenge_participant WHERE challenge_id=$1 AND profile_id=$2 FOR UPDATE`, [id, actor]);
      if (!participant) throw new NotFoundException('Join the challenge before tracking holdings');
      const holdings: TrackedHolding[] = (input ?? participant.tracked_holdings ?? [])
        .map((holding: TrackedHolding) => ({ pool: holding.pool, quantity: holding.quantity }))
        .sort((a: TrackedHolding, b: TrackedHolding) => a.pool.localeCompare(b.pool));
      if (!holdings.length) throw new BadRequestException('Configure tracked holdings first');
      if (input && participant.tracked_holdings && JSON.stringify(holdings) !== JSON.stringify(participant.tracked_holdings)) {
        throw new ConflictException('Tracked quantities are fixed for this participation');
      }
      const [existing] = await tx.query(`SELECT valuation_source FROM challenge_checkin
        WHERE participant_id=$1 AND idempotency_key=$2`, [participant.id, key]);
      if (existing) {
        if (existing.valuation_source !== 'coingecko') throw new ConflictException('Idempotency key already used');
        return this.participant(tx, id, actor);
      }
      this.assertActive(challenge);
      if (!participant.tracked_holdings) {
        const [dashboard] = await tx.query('SELECT spec FROM dashboard WHERE id=$1 FOR SHARE', [participant.dashboard_id]);
        const pools = new Set(dashboard.spec.charts.map((chart: { pool: string }) => chart.pool));
        if (holdings.some(holding => !pools.has(holding.pool))) {
          throw new BadRequestException('Each tracked pool must appear in the participant dashboard');
        }
      }
      const result = await this.market.get('networks/solana/pools/multi/' + holdings.map(holding => holding.pool).join(','));
      if (!Array.isArray(result?.data) || result.data.some((pool: PoolPrice) => !pool || typeof pool.id !== 'string')) {
        throw new BadGatewayException('CoinGecko returned invalid pool data');
      }
      const pools = new Map<string, PoolPrice>(result.data.map((pool: PoolPrice) => [pool.id, pool]));
      const prices = holdings.map(holding => {
        const pool = pools.get('solana_' + holding.pool);
        const raw = pool?.attributes?.base_token_price_usd;
        const price = Number(raw);
        if (raw === null || raw === undefined || String(raw).trim() === '' || !Number.isFinite(price) || price < 0) {
          throw new BadGatewayException('CoinGecko price unavailable for a tracked pool');
        }
        return { ...holding, baseTokenPriceUsd: price };
      });
      const balance = Math.round(prices.reduce((sum, price) => sum + price.quantity * price.baseTokenPriceUsd, 0) * 100) / 100;
      if (!Number.isFinite(balance) || balance > 1_000_000_000) {
        throw new BadRequestException('Tracked value exceeds the supported balance limit');
      }
      const pricedAt = new Date();
      await tx.query(`INSERT INTO challenge_checkin (participant_id, idempotency_key, balance_usd,
        net_contributions_usd, valuation_source, market_prices, priced_at)
        VALUES ($1,$2,$3,$4,'coingecko',$5,$6)`,
      [participant.id, key, balance, participant.net_contributions_usd, JSON.stringify(prices), pricedAt]);
      await tx.query(`UPDATE challenge_participant SET current_balance_usd=$2,
        tracked_holdings=$3, valuation_source='coingecko', priced_at=$4, updated_at=clock_timestamp() WHERE id=$1`,
      [participant.id, balance, JSON.stringify(holdings), pricedAt]);
      return this.participant(tx, id, actor);
    });
  }

  async leaderboard(id: string, query: ChallengeLeaderboard) {
    await this.read(id);
    const order = query.sort === 'profit'
      ? '(p.current_balance_usd-p.initial_capital_usd-p.net_contributions_usd) DESC'
      : 'p.current_balance_usd DESC';
    return this.db.query(`SELECT ${participantColumns},
      row_number() OVER (ORDER BY ${order}, p.joined_at, p.id)::int AS rank
      FROM challenge_participant p JOIN goal_challenge c ON c.id=p.challenge_id
      JOIN profile author ON author.id=p.profile_id WHERE p.challenge_id=$1
      ORDER BY ${order}, p.joined_at, p.id LIMIT 30 OFFSET $2`, [id, Number(query.offset ?? 0)]);
  }

  async history(id: string, participantId: string, query: ChallengePage) {
    await this.read(id);
    const [participant] = await this.db.query(`SELECT id FROM challenge_participant
      WHERE id=$1 AND challenge_id=$2`, [participantId, id]);
    if (!participant) throw new NotFoundException('Participant not found');
    return this.db.query(`SELECT ${checkinColumns} FROM challenge_checkin
      WHERE participant_id=$1 ORDER BY created_at DESC, id LIMIT 30 OFFSET $2`,
    [participantId, Number(query.offset ?? 0)]);
  }

  async close(id: string, actor: string) {
    const [rows] = await this.db.query(`UPDATE goal_challenge SET closed_at=COALESCE(closed_at, now())
      WHERE id=$1 AND creator_id=$2 RETURNING id`, [id, actor]);
    if (!rows.length) throw new NotFoundException('Challenge not found');
    return this.read(id);
  }
}
