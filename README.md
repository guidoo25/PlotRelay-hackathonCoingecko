# PlotRelay

**Which token moved your wallet today? And when did it last trade?** PlotRelay turns Solana wallet balances, pool activity and market prices into a panel you can pin to your Android home screen.

[**Watch the demo on YouTube**](https://www.youtube.com/watch?v=c0qIGwCXL3A) · **Available on the Solana Mobile dApp Store** · [**Download the signed APK · v0.1.5**](releases/PlotRelay-0.1.5-release.apk?raw=true) · [Live site](https://plotrelay.593ec.net/) · [Judge walkthrough](#judge-walkthrough) · [Seeker gallery](#seeker-exclusives) · [Build and verify](#build-and-verify)

**Superteam × CoinGecko Long Tail Hackathon** · **Solana Mobile dApp Store** · Android 8+ · Kotlin & Jetpack Compose · NestJS

<p align="center">
  <img src="docs/screenshots/community.png" width="30%" alt="Community feed with price targets and portfolio mosaics">
  <img src="docs/screenshots/agent.png" width="30%" alt="AI agent with a wallet and time period selected">
  <img src="docs/screenshots/editor.png" width="30%" alt="Mosaic editor with resize controls around the selected tile">
</p>

## What was built from 1 Dec onwards

The hackathon feature is a Solana home screen mosaic that answers two questions about long-tail tokens. **When did the token last trade? Are people still buying?** Trade Radar pairs a price with the time since the last swap. Buy Radar adds buying activity and pool liquidity. Users can pin both views to Android and refresh them without opening PlotRelay.

The repository starts with its [first commit on 2 December 2026](https://github.com/guidoo25/PlotRelay-hackathonCoingecko/commit/8e31b1945a6f080b8de75ef7462bb1470441d1d1). The following milestones are visible in the source history.

- **7 Dec** · [Token Pulse service](https://github.com/guidoo25/PlotRelay-hackathonCoingecko/commit/c93b4731176c49780635342e635577e48055604b) for market activity.
- **8 Dec** · [Android trade preview](https://github.com/guidoo25/PlotRelay-hackathonCoingecko/commit/8d0500f24f8e8f8352bb1bd3ff432427f2ed311c) for inspecting a quote before signing.
- **13 Dec** · [Trade Radar tests and Seeker widget integration](https://github.com/guidoo25/PlotRelay-hackathonCoingecko/commit/1705d92e119120718b6a3ac14f50815319cdbc56).
- **15 Dec** · Published on the **Solana Mobile dApp Store**, plus first-launch AI mosaic onboarding, Alerts inbox with per-category notification toggles, and in-flight CoinGecko cache hardening.

## Judge walkthrough

[Watch the Android demo](https://www.youtube.com/watch?v=c0qIGwCXL3A) to see wallet sign-in, the community feed, home screen widgets, Seeker previews and a Jupiter quote. The demo stops before submitting a swap.

You can explore PlotRelay without a funded wallet. Install the APK, open **Test mode** and choose a preset public wallet. The app needs internet access for market data and remote visualizations.

1. **Build a panel.** Open the AI agent and ask “Show what moved my wallet in the last 24 hours.” Open the draft in the editor. Tap a tile, then drag a corner to resize it.
2. **Check a quiet token.** Open **Visualizations → Order Flow → Market Heartbeat**. Look at the time since the last trade alongside the price. A gray question mark means the timestamp is missing. A red flat line means the last known trade was at least an hour ago.
3. **Pin it.** Save the panel and pin it to the Android home screen. Compare the animated in-app panel with the widget's most recent snapshot.
4. **Inspect a quote.** In **My wallet**, search for SOL and open the buy preview. Compare the Jupiter quote for your amount with CoinGecko's reference, then inspect **24 h**, **Safety** and **Liquidity**. You can stop here without signing a transaction.

## Widget categories

PlotRelay includes 72 modular data widgets that combine into a personalized mosaic on your Android home screen across 12 categories:

- **Portfolio** — wallet balances, holdings breakdown, and sector allocation.
- **PnL** — daily profit & loss streaks, winners, and losers.
- **Order Flow** — live buy/sell pressure, market heartbeat, and recent trade activity.
- **Token Pulse** — single-token price action, targets, and 24h momentum.
- **Market** — broad Solana market snapshots and sector races.
- **Discovery** — trending and hot pools across Solana DEXs.
- **Liquidity** — pool depth, whale concentration, and LP health.
- **Security** — mint/freeze authority and contract safety checks.
- **RWA** — tokenized stocks (xStocks) and stablecoin parity spreads.
- **News** — live token headlines and catalysts.
- **Charts** — multi-timeframe price and volume visualizations.
- **Clock** — market session clocks and portfolio pulse timers.

## Seeker exclusives

Open **Visualizations → Seeker** on a Solana Seeker. On other Android phones the designs appear locked. These previews use sample data so judges can inspect all four designs on any device.

| **Seeker Reactor** | **Seeker Lighthouse** |
| --- | --- |
| ![Reactor displaying the combined USD value and separate SKR and SOL balances](docs/screenshots/seeker/reactor.png) | ![Lighthouse showing price, buy activity, score and liquidity for a candidate token](docs/screenshots/seeker/lighthouse.png) |
| See the combined value of SKR and SOL and how much each contributes. | Inspect the leading buy-radar result alongside its liquidity and activity. |
| **Seeker Observatory** | **Seeker Conch** |
| ![Observatory comparing six-hour volume for three Solana pools](docs/screenshots/seeker/observatory.png) | ![Conch displaying a market headline, token symbol and price movement](docs/screenshots/seeker/conch.png) |
| Compare six-hour volume across three active pools. | Read a headline beside the token symbol and its price change. |

The [Seeker implementation](plotrelay-native/app/src/main/java/com/example/plotrelay/presentation/rive/SeekerScenes.kt) checks the phone model. SKR holdings affect the Reactor's display and do not grant access. A compatible phone can also substitute Seeker scenes into AI-generated panels.

## Long-tail token activity

A flat price can hide very different trading histories. PlotRelay reports elapsed time since the **token's** last recorded trade. A trade may have occurred in a different pool from the one shown for volume and liquidity.

![Market Heartbeat with a live signal, last trade time, reference price and 24-hour pool activity](backend/visualizations/dyn-market-heartbeat-v1.png)

**Six-token designs in this repository** · Availability in the app depends on the deployed catalog. Both designs use the same grouped request and preserve your token order. If you use a wallet instead of a custom list, the backend selects up to six holdings by USD value.

| Trade Radar | Duck Desk |
| --- | --- |
| ![Radar with six numbered signals linked to token prices and last trades](backend/visualizations/dyn-trade-radar-v1.png) | ![Six duck traders with color-coded elapsed times and prices](backend/visualizations/dyn-duck-desk-v1.png) |
| Match each numbered contact to its price and last trade. | Read the same data with a brief greeting that plays once. |

## How CoinGecko API is used

PlotRelay runs on CoinGecko Pro (`pro-api.coingecko.com`) through [CoinGeckoClient](backend/src/market/coingecko.client.ts), which provides in-memory TTL caching, in-flight request deduplication, and RPM/daily protection limits so home-screen widgets and mobile alerts stay responsive without redundant upstream calls.

### Core data flows

| Question | Data and implementation |
| --- | --- |
| Which holdings matter most? | [Wallet sources](backend/src/market/wallet-sources.service.ts) use CoinGecko wallet balances and batched token data to rank positions, classify portfolio DNA, and calculate multi-day PnL. |
| Is the price current? | [Token Pulse](backend/src/market/token-pulse.service.ts) uses token timestamps, pool reserves, volume, transaction counts, and fallback trade feeds. |
| Where is whale or flow risk? | [Whale Lake](backend/src/market/whale-lake.service.ts) and [Wallet Order Flow](backend/src/market/wallet-order-flow.service.ts) inspect top holders, holder charts, and multi-pool buy/sell pressure. |
| What about long-tail & RWA discovery? | [Discovery](backend/src/market/discovery.ts), [Hot Pools](backend/src/market/hot-pools.service.ts), [Scenarios](backend/src/market/scenarios.ts), [Sector Race](backend/src/market/sector-race.service.ts), [News Flash](backend/src/market/news-flash.service.ts), and [RWA Vault](backend/src/market/rwa-vault.service.ts) surface 1h volume spikes, whale buys, tokenized stock spreads, sector leaders, and <6h headlines. |
| What would I receive? | [Smart Swap](plotrelay-native/app/src/main/java/com/example/plotrelay/presentation/screens/TradePreviewSheet.kt) compares indicative Jupiter quotes at 10, 50, 100 and 500 USDC against CoinGecko reference prices. If Jupiter has no route, the app withholds the receive estimate. |

### CoinGecko API endpoints used

| API Surface | Endpoints | Used for |
| --- | --- | --- |
| **On-Chain Wallets** | `onchain/wallets/{address}/balances` (`networks=solana`) | Wallet holdings, USD valuation, portfolio DNA, 15-day PnL, gap detection, and channel selection for Trade Radar / Duck Desk. |
| **On-Chain Tokens** | `onchain/networks/solana/tokens/{address}` (`include=top_pools`), `.../tokens/multi/{addresses}`, `.../tokens/{address}/info` | Live price, 24h change, top pools, reserve liquidity, GT security score, mint/freeze authority status, and batched token cards. |
| **On-Chain Trades & Holders** | `onchain/networks/solana/tokens/{address}/trades`, `.../top_holders`, `.../holders_chart` (`days=30`) | Last trade age (`<1m` to `1h+` / `NEW`), pool swap price, top-10 whale concentration, and 30-day holder trends. |
| **On-Chain Pools & Search** | `onchain/networks/solana/pools`, `.../trending_pools`, `onchain/pools/megafilter`, `onchain/search/pools`, `onchain/networks/{net}/pools/{address}`, `.../pools/multi/{addresses}`, `.../pools/{address}/trades` | Pool discovery, Market Bakery & Whale Harbor feeds, Buy Radar filtering, RWA pool parity, and multi-pool order flow. |
| **On-Chain OHLCV** | `onchain/networks/solana/tokens/{address}/ohlcv/hour`, `.../ohlcv/day`, `onchain/networks/solana/pools/{address}/ohlcv/{timeframe}` | Hourly volume-growth calculations, Buy-the-Dip / What-If 7d–30d historical simulations, and chart previews. |
| **Pro Market, RWA & News** | `simple/price`, `simple/token_price/solana`, `coins/list` (`include_platform=true`), `coins/markets` (`7d`), `rwas/markets`, `coins/categories`, `search/trending`, `news` | USDC reference pricing, 7d price change & ATH delta, CoinGecko-to-Solana mint resolution, xStocks reference spreads, sector performance, and live token headlines. |

### How News, Seeker & Alerts combine those endpoints

- **News Flash & Seeker Conch** ([news-flash.service.ts](backend/src/market/news-flash.service.ts)) resolve wallet/mint holdings via `onchain/wallets/{address}/balances`, `onchain/networks/solana/tokens/{mint}`, and `coins/list`, fetch 24h metrics from `coins/markets`, and pull token headlines from CoinGecko `news` (`per_page=20`, `type=news`, `coin_id`).
- **Seeker Reactor** ([SeekerScenes.kt](plotrelay-native/app/src/main/java/com/example/plotrelay/presentation/rive/SeekerScenes.kt)) combines live `SKR` and `SOL` wallet valuations from `onchain/wallets/{address}/balances`.
- **Seeker Lighthouse & Observatory** ([hot-pools.service.ts](backend/src/market/hot-pools.service.ts)) reuse `onchain/networks/solana/trending_pools`, `onchain/networks/solana/tokens/{mint}/info`, and `onchain/pools/megafilter` for Buy Radar targets and 6h pool volume leaders.
- **Mobile Widget Alerts** ([widget-alerts.service.ts](backend/src/notifications/widget-alerts.service.ts)) evaluate saved price targets, <6h CoinGecko headlines, and ±10% 24h single-token moves hourly, respecting each user's **My alerts** preferences.

### Complementary integrations

- **ShedGecko** ([shedgecko.service.ts](backend/src/market/shedgecko.service.ts)) · `shedgecko.app/data/snapshot.json` powers the Launchyard and Departure Board launchpad survival widgets (`Pump.fun`, `Bonk.fun`, `Meteora DBC`, `LaunchLab`, `StonkFun`).
- **Jupiter Swap** ([jupiter.service.ts](backend/src/market/jupiter.service.ts)) · `api.jup.ag/swap/v1` (or `lite-api.jup.ag/swap/v1`) builds indicative quotes and Solana swap transactions for Smart Swap.
- **Solana RPC** ([solana-rpc.client.ts](backend/src/market/solana-rpc.client.ts)) · `getTokenSupply` and on-chain checks for SPL decimals, verified holdings, and transaction verification.
- **DeepSeek & Firebase Cloud Messaging** · DeepSeek assists AI mosaic drafting and concise News Flash summaries; FCM delivers configurable mobile alerts (`notification_preferences` & `notification_log`).

## How Solana Mobile is used

[Android widgets](plotrelay-native/app/src/main/java/com/example/plotrelay/widget/PlotRelayWidgetProvider.kt) let users check and refresh a saved mosaic directly on the home screen. Solana Seeker owners can also use [four exclusive designs](#seeker-exclusives).

| Question | Implementation |
| --- | --- |
| What am I signing? | [Seeker Connect and Mobile Wallet Adapter](plotrelay-native/app/src/main/java/com/example/plotrelay/data/repository/WalletAuthenticator.kt) request a sign-in message. The [backend](backend/src/auth/wallet.ts) verifies the challenge. A Solana Mainnet swap requires a separate wallet approval. |
| How do new designs reach the phone? | The [registry](backend/src/visualizations/dynamic-rives.json) declares sizes, motion, minimum app version and asset hash. [Android](plotrelay-native/app/src/main/java/com/example/plotrelay/presentation/rive/DynamicRive.kt) binds the data and [verifies the downloaded animation](plotrelay-native/app/src/main/java/com/example/plotrelay/data/repository/RiveAssets.kt). Compatible designs can ship through the backend and Cloudflare R2. |

## Signed Android release · Solana Mobile dApp Store

| Field | Value |
| --- | --- |
| Distribution | **Available on Solana Mobile dApp Store** + direct signed APK |
| Package | `com.plotrelay.guido` |
| Release | **0.1.5** · version code **7** |
| Minimum version | Android 8.0 · API 26 |
| APK SHA-256 | `db47f8f9df40c081c1448cc9d10632c9ac136d07709b6ffa2b2c2750271fd659` |

Install directly from the **Solana Mobile dApp Store** or download the [APK](releases/PlotRelay-0.1.5-release.apk?raw=true) and open it on Android. If prompted, allow installation from the app you used to download it. For USB installation from a checkout, run the following commands.

```sh
shasum -a 256 releases/PlotRelay-0.1.5-release.apk
adb install -r releases/PlotRelay-0.1.5-release.apk
```

## Build and verify

To evaluate the signed APK, install it and connect to the internet. It uses the hosted API and downloads widget assets directly. No local build or API key is required for the walkthrough.

**For developers.** The public source tree includes preview images and implementation code. Editable artwork, standalone widget animation binaries, local credentials and signing material are excluded. Some animations and rendering tests require private assets. The APK includes the login and buy-preview animations.

### Backend

Use Node.js 20+, pnpm and PostgreSQL. Set `DATABASE_URL` and `COINGECKO_API_KEY` in the local environment before starting the service. See [environment settings](backend/.env.example).

```sh
cd backend
cp .env.example .env
pnpm install --frozen-lockfile
pnpm run build
node --test test/dynamic-rives.test.cjs test/market-heartbeat.test.cjs test/trade-radar.test.cjs test/jupiter-refresh.test.cjs test/trade-comparison.test.cjs
pnpm run start
```

### Android

Use JDK 17 and Android SDK 36. The project targets the hosted API by default. For a local backend on the emulator, append `-PapiUrl=http://10.0.2.2:3000/api`. Configure your own asset origin and client access for remote animations. See the [Android guide](plotrelay-native/README.md).

```sh
cd plotrelay-native
./gradlew :app:assembleDebug
```

### Further reading

[Dynamic catalog](docs/dynamic-rives.md) · [Quote refresh and caching](backend/SWAP-REFRESH.md) · [Swap details](docs/smart-swap.md) · [Seeker tests](plotrelay-native/app/src/androidTest/java/com/example/plotrelay/SeekerScenesTest.kt)
