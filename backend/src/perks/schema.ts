import { MigrationInterface, QueryRunner } from 'typeorm';

export class TokenPerks1796170000000 implements MigrationInterface {
  async up(db: QueryRunner) {
    await db.query(`CREATE TABLE token_perk (
      id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
      creator_id uuid NOT NULL REFERENCES profile(id),
      merchant_name text NOT NULL, title text NOT NULL, benefit text NOT NULL,
      token_mint text NOT NULL, token_symbol text NOT NULL,
      minimum_balance text NOT NULL,
      starts_at timestamptz NOT NULL, ends_at timestamptz NOT NULL,
      closed_at timestamptz,
      created_at timestamptz NOT NULL DEFAULT now(),
      CHECK (ends_at > starts_at)
    )`);
    await db.query('CREATE INDEX token_perk_feed ON token_perk (created_at DESC, id)');
  }
  async down(db: QueryRunner) { await db.query('DROP TABLE token_perk'); }
}
