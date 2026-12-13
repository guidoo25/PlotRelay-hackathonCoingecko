import { CatalogPass1796170200000 } from "./premium/schema";
import { SocialAccounts1796169700000 } from "./social/schema";
import 'dotenv/config';
import { DataSource, MigrationInterface, QueryRunner } from 'typeorm';
import { Dashboard } from './dashboard.entity';
import { Visualization } from './visualizations/visualization.entity';
import { TokenPerks1796170000000 } from './perks/schema';
import { SolanaPayments1796170100000 } from './payments/schema';
import { ChallengeMarketValuations1796169900000, PublicChallenges1796169800000 } from './challenges/schema';

class CreateDashboard1796169600000 implements MigrationInterface {
  async up(db: QueryRunner) {
    await db.query(`CREATE TABLE dashboard (
      id uuid PRIMARY KEY DEFAULT gen_random_uuid(), title varchar NOT NULL,
      spec jsonb NOT NULL, "ownerHash" text NOT NULL,
      "originalId" uuid REFERENCES dashboard(id), "publishedAt" timestamptz,
      "createdAt" timestamp NOT NULL DEFAULT now()
    )`);
    await db.query('CREATE INDEX dashboard_feed ON dashboard ("publishedAt" DESC, id) WHERE "publishedAt" IS NOT NULL');
  }
  async down(db: QueryRunner) { await db.query('DROP TABLE dashboard'); }
}

export const database = new DataSource({
  type: 'postgres', url: process.env.DATABASE_URL, entities: [Dashboard, Visualization],
  migrations: [CreateDashboard1796169600000, SocialAccounts1796169700000, PublicChallenges1796169800000,
    ChallengeMarketValuations1796169900000, TokenPerks1796170000000, SolanaPayments1796170100000, CatalogPass1796170200000], synchronize: false,
});
