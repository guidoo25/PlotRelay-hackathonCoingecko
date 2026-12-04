import { MigrationInterface, QueryRunner } from 'typeorm';

export class PublicChallenges1796169800000 implements MigrationInterface {
  async up(db: QueryRunner) {
    await db.query(`
      CREATE TABLE goal_challenge (
        id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
        creator_id uuid NOT NULL REFERENCES profile(id),
        title varchar(120) NOT NULL,
        description varchar(1500) NOT NULL DEFAULT '',
        target_amount_usd numeric(18,2) NOT NULL CHECK (target_amount_usd > 0),
        product_url text,
        ends_at timestamptz,
        closed_at timestamptz,
        created_at timestamptz NOT NULL DEFAULT now()
      );
      CREATE TABLE challenge_participant (
        id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
        challenge_id uuid NOT NULL REFERENCES goal_challenge(id),
        profile_id uuid NOT NULL REFERENCES profile(id),
        dashboard_id uuid NOT NULL REFERENCES dashboard(id),
        initial_capital_usd numeric(18,2) NOT NULL CHECK (initial_capital_usd >= 0),
        current_balance_usd numeric(18,2) NOT NULL CHECK (current_balance_usd >= 0),
        net_contributions_usd numeric(18,2) NOT NULL DEFAULT 0,
        joined_at timestamptz NOT NULL DEFAULT now(),
        updated_at timestamptz NOT NULL DEFAULT now(),
        UNIQUE (challenge_id, profile_id)
      );
      CREATE TABLE challenge_checkin (
        id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
        participant_id uuid NOT NULL REFERENCES challenge_participant(id),
        idempotency_key uuid NOT NULL,
        balance_usd numeric(18,2) NOT NULL CHECK (balance_usd >= 0),
        net_contributions_usd numeric(18,2) NOT NULL,
        note varchar(1500) NOT NULL DEFAULT '',
        created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
        UNIQUE (participant_id, idempotency_key)
      );
      CREATE INDEX goal_challenge_feed ON goal_challenge(created_at DESC, id);
      CREATE INDEX challenge_participant_profile ON challenge_participant(profile_id, challenge_id);
      CREATE INDEX challenge_checkin_history ON challenge_checkin(participant_id, created_at DESC, id);
    `);
  }

  async down(db: QueryRunner) {
    await db.query('DROP TABLE challenge_checkin, challenge_participant, goal_challenge');
  }
}

export class ChallengeMarketValuations1796169900000 implements MigrationInterface {
  async up(db: QueryRunner) {
    await db.query(`
      ALTER TABLE challenge_participant
        ADD COLUMN tracked_holdings jsonb,
        ADD COLUMN valuation_source text NOT NULL DEFAULT 'self_reported'
          CHECK (valuation_source IN ('self_reported', 'coingecko')),
        ADD COLUMN priced_at timestamptz;
      ALTER TABLE challenge_checkin
        ADD COLUMN valuation_source text NOT NULL DEFAULT 'self_reported'
          CHECK (valuation_source IN ('self_reported', 'coingecko')),
        ADD COLUMN market_prices jsonb,
        ADD COLUMN priced_at timestamptz;
    `);
  }

  async down(db: QueryRunner) {
    await db.query(`
      ALTER TABLE challenge_checkin DROP COLUMN valuation_source, DROP COLUMN market_prices, DROP COLUMN priced_at;
      ALTER TABLE challenge_participant DROP COLUMN tracked_holdings, DROP COLUMN valuation_source, DROP COLUMN priced_at;
    `);
  }
}
