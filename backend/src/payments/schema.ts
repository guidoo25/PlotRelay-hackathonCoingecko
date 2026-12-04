import { MigrationInterface, QueryRunner } from 'typeorm';

export class SolanaPayments1796170100000 implements MigrationInterface {
  async up(db: QueryRunner) {
    await db.query(`CREATE TABLE payment_order (
      id uuid PRIMARY KEY DEFAULT gen_random_uuid(), creator_id uuid NOT NULL REFERENCES profile(id),
      idempotency_key uuid NOT NULL, recipient text NOT NULL, label text NOT NULL,
      fiat_amount text NOT NULL, currency text NOT NULL, usdc_raw bigint NOT NULL CHECK(usdc_raw > 0),
      network text NOT NULL, mint text NOT NULL, reference text NOT NULL UNIQUE,
      exchange_rate jsonb NOT NULL, expires_at timestamptz NOT NULL,
      signature text UNIQUE, paid_at timestamptz, created_at timestamptz NOT NULL DEFAULT now(),
      UNIQUE(creator_id, idempotency_key)
    )`);
    await db.query(`CREATE TABLE payment_swap (
      id uuid PRIMARY KEY DEFAULT gen_random_uuid(), order_id uuid NOT NULL REFERENCES payment_order(id),
      actor_id uuid NOT NULL REFERENCES profile(id), request_id text NOT NULL,
      transaction text NOT NULL, quote jsonb NOT NULL, expires_at timestamptz NOT NULL
    )`);
  }
  async down(db: QueryRunner) {
    await db.query('DROP TABLE payment_swap');
    await db.query('DROP TABLE payment_order');
  }
}
