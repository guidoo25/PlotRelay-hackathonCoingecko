import { MigrationInterface, QueryRunner } from 'typeorm';

export class SocialAccounts1796169700000 implements MigrationInterface {
  async up(db: QueryRunner) {
    await db.query(`
      CREATE TABLE profile (id uuid PRIMARY KEY DEFAULT gen_random_uuid(), wallet text UNIQUE NOT NULL, name text NOT NULL, bio text NOT NULL DEFAULT '');
      CREATE TABLE wallet_challenge (id uuid PRIMARY KEY, wallet text NOT NULL, message text NOT NULL, expires timestamptz NOT NULL);
      CREATE TABLE wallet_session (digest text PRIMARY KEY, profile_id uuid NOT NULL REFERENCES profile, expires timestamptz NOT NULL);
      CREATE TABLE reaction (panel uuid REFERENCES dashboard, actor uuid REFERENCES profile, kind text CHECK(kind IN ('like','save')), PRIMARY KEY(panel,actor,kind));
      CREATE TABLE panel_comment (id uuid PRIMARY KEY DEFAULT gen_random_uuid(), panel uuid NOT NULL REFERENCES dashboard, actor uuid NOT NULL REFERENCES profile, body text NOT NULL, created timestamptz NOT NULL DEFAULT now());
      CREATE TABLE following (actor uuid REFERENCES profile, target uuid REFERENCES profile, PRIMARY KEY(actor,target), CHECK(actor<>target));
      CREATE INDEX dashboard_author ON dashboard ("ownerHash", "publishedAt");
      CREATE INDEX comment_panel ON panel_comment(panel,created);
    `);
  }
  async down(db: QueryRunner) {
    await db.query('DROP INDEX dashboard_author; DROP TABLE following,panel_comment,reaction,wallet_session,wallet_challenge,profile');
  }
}
