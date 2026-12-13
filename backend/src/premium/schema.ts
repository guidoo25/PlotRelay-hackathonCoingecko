import { MigrationInterface, QueryRunner } from 'typeorm';

export class CatalogPass1796170200000 implements MigrationInterface {
  async up(db: QueryRunner) {
    await db.query(`CREATE TABLE catalog_pass (
      wallet text PRIMARY KEY, recipient text NOT NULL, lamports bigint NOT NULL CHECK (lamports > 0),
      reference text NOT NULL UNIQUE, blockhash text NOT NULL, last_height bigint NOT NULL,
      signature text UNIQUE, paid_at timestamptz, created_at timestamptz NOT NULL DEFAULT now(),
      CHECK ((signature IS NULL) = (paid_at IS NULL))
    )`);
  }
  async down(db: QueryRunner) { await db.query('DROP TABLE catalog_pass'); }
}
