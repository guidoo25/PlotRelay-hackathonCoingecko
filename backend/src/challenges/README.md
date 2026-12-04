# Public goal challenges

Challenges group public dashboards around a shared purchase or savings target in USD.
Participants declare their starting capital. They can track fixed quantities of
base tokens from their dashboard's Solana pools using CoinGecko market prices,
or submit their balance and cumulative net contributions manually. Participation
and snapshot responses expose `valuationSource` as `coingecko` or `self_reported`.
The challenge-level source is `participant_specific`. Token quantities are user
entered (`holdingsSource: "user_entered"`) and describe a tracking portfolio.
The product URL is metadata. Store price collection, verification of wallet token
balances, swaps, and automatic conversion are future integrations.

## Setup

Use the backend's existing environment and wallet authentication.

```sh
npm run build
npm run migrate
npm start
```

Writes require `Authorization: Bearer <session token>`. Joining requires a published
dashboard owned by that session's profile. A user may join each challenge once.
Starting capital and dashboard association are immutable after joining. To adopt
someone else's board, use the existing dashboard remix endpoint, publish the copy,
and join with its ID.

## API

All routes use the `/api` prefix. Lists return up to 30 items and accept a numeric
`offset`. Public responses include profile IDs and names.

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/challenges` | Create a public goal |
| GET | `/challenges?q=Aruba&scope=all&offset=0` | Browse goals |
| GET | `/challenges?scope=mine` | Goals created or joined by the authenticated user |
| GET | `/challenges/:id` | Goal, creator, status and participant count |
| PUT | `/challenges/:id/participation` | Join using an owned, published board |
| GET | `/challenges/:id/participation` | Authenticated user's progress |
| POST | `/challenges/:id/checkins` | Append a progress snapshot |
| PUT | `/challenges/:id/holdings` | Configure fixed token quantities and value them with CoinGecko |
| POST | `/challenges/:id/valuation` | Refresh the participant's CoinGecko valuation |
| GET | `/challenges/:id/leaderboard?sort=progress` | Rank by current balance toward the shared goal |
| GET | `/challenges/:id/leaderboard?sort=profit` | Rank by absolute USD profit or loss |
| GET | `/challenges/:id/participants/:participantId/checkins` | Public progress history, newest first |
| PUT | `/challenges/:id/close` | Creator closes a goal |

Create a goal with a positive target, up to two decimal places. `description`,
`productUrl`, and a future ISO `endsAt` are optional.

```json
{
  "title": "My PS5 Pro",
  "description": "Following our progress toward the same purchase",
  "targetAmountUsd": 700,
  "productUrl": "https://example.com/product"
}
```

Join with starting capital of zero or more.

```json
{
  "dashboardId": "<owned published dashboard UUID>",
  "initialCapitalUsd": 200
}
```

Append progress using a fresh UUID as `idempotencyKey`. `netContributionsUsd` is
the cumulative amount deposited minus withdrawn since joining, excluding initial
capital. It can be negative after withdrawals. A note is optional.

```json
{
  "idempotencyKey": "<new UUID for this snapshot>",
  "currentBalanceUsd": 350,
  "netContributionsUsd": 100,
  "note": "Added 100 USD to my savings"
}
```

That example produces 50 USD of profit, 50% progress, and 350 USD remaining toward
a 700 USD goal. Progress is capped at 100%, while the full balance is preserved.
`goalReached` reflects the current reported balance and may change if it falls.
Amounts are stored as fixed-point decimals. The profit ranking accounts for
contributions and withdrawals and compares absolute USD amounts.

Repeat a join with the same input to retrieve the existing participation. Reuse a
check-in's idempotency key only with its original payload. Repeated check-ins return
the original snapshot without reverting newer progress. Conflicting retries return
409. Closing is idempotent and freezes new joins and check-ins. An optional end date
also freezes writes when reached. History and rankings remain public.

## CoinGecko valuation

After joining, configure the quantities of the base tokens of pools appearing
in your published dashboard. For example, if a pool's base token is SOL, `quantity`
is a number of SOL tokens. LP shares and quote tokens require different valuation
logic. Each pool can appear once, with up to 12 holdings.

```json
{
  "idempotencyKey": "<new UUID>",
  "holdings": [
    { "pool": "<Solana pool address in your dashboard>", "quantity": 2 }
  ]
}
```

`PUT /challenges/:id/holdings` uses the existing CoinGecko client and API key to
fetch `/onchain/networks/solana/pools/multi/{addresses}`. The service calculates
`sum(quantity * base_token_price_usd)`, rounds the total to cents, and saves a
snapshot with the prices used and `pricedAt`, the server's observation time.
Initial capital and previous declared net contributions remain the baseline for
profit calculations. Quantities are fixed once configured. Repeating a request
with the same key preserves the stored result and avoids another API call.

Send `{ "idempotencyKey": "<new UUID>" }` to `POST /challenges/:id/valuation` to
fetch fresh prices and update the balance, progress, remaining amount and ranking.
Rankings use the latest stored snapshot, whose timestamp is included in responses.
Refreshing is explicit; this version has no scheduled repricing worker.
Once CoinGecko tracking is configured, manual balance check-ins are rejected.
Missing or invalid pool prices fail the whole refresh and preserve the previous
balance and history. A market data outage never resets a holding to zero.

## Verification

The integration test uses PostgreSQL and an HTTP server with the same validation
and authentication as the application. Every run creates its own isolated schema
and removes it afterward. It exercises migrations, permissions, concurrent retries,
contribution accounting, rankings, goal crossings, expiration and closure.

```sh
npm run build
node --test test/challenges.test.cjs
```

The test reads `CHALLENGE_TEST_DATABASE_URL` or falls back to `DATABASE_URL` from
the existing backend environment. The database user needs permission to create
and remove the isolated test schema.
