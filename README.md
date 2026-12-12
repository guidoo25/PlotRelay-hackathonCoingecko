# PlotRelay

Which holding moved your Solana wallet today? PlotRelay lets you combine portfolio changes, token liquidity and price targets in a mosaic you can pin to your Android home screen.

[Download the signed Android APK · v0.1.1](https://raw.githubusercontent.com/guidoo25/PlotRelay-hackathonCoingecko/main/releases/PlotRelay-0.1.1-release.apk)

<img src="docs/screenshots/community.png" width="28%" alt="Community feed with price targets and portfolio mosaics"> <img src="docs/screenshots/agent.png" width="28%" alt="AI agent with wallet and time period options"> <img src="docs/screenshots/editor.png" width="28%" alt="Mosaic editor with a selected visualization">

## What to try

After signing in, open the AI agent and generate a mosaic for your wallet. Open the draft in the editor, select a visualization and drag a corner to resize it. Save the panel and pin it to your Android home screen. Compare the widget with the interactive version in the app.

## How CoinGecko API is used

The NestJS backend requests Solana wallet balances, token prices, pool liquidity and token metadata from [CoinGecko API](https://www.coingecko.com/en/api). Token Pet uses market and liquidity signals to show how one token is doing. Target Ascent compares the latest price with the entry price and the user's goal. The backend caches responses and combines concurrent requests for the same data.

The [CoinGecko client](backend/src/market/coingecko.client.ts) reads the API key from the server environment. The Android app fetches the resulting data from PlotRelay.

## How Solana Mobile is used

The [native Kotlin client](plotrelay-native/app/src/main/java/com/example/plotrelay/data/repository/WalletAuthenticator.kt) connects through Mobile Wallet Adapter on Solana Mainnet. The wallet signs a login challenge. The [backend](backend/src/auth/wallet.ts) checks the signature and consumes the challenge. Signing in requires no token transfer. A Jupiter swap is a separate action requiring transaction approval in the wallet.

## Built during Long Tail

The repository history starts on December 2, 2026. Work during the hackathon included the Android home-screen widget, the Kotlin mosaic editor, wallet authentication, CoinGecko market data integration, AI-generated layouts and widget alerts.

## Install and try PlotRelay

1. Download the APK above on an Android 8.0 or newer device.
2. Open the downloaded file and follow the Android installation prompt. Android may ask you to allow app installs from the browser or file manager you used.
3. Open **PlotRelay**. Tap **Connect with wallet** to sign in with a compatible Solana wallet such as Phantom. Approve the sign-in message in the wallet. PlotRelay uses Solana Mainnet.
4. To explore without connecting a wallet, tap **Test mode** on the sign-in screen.

The signed APK uses PlotRelay's hosted backend. You can install it without building the project or running a local server.

| Field | Value |
| --- | --- |
| Application ID | `com.plotrelay.guido` |
| Release | `0.1.1` (version code `2`) |
| Minimum Android version | Android 8.0 (API 26) |
| APK SHA-256 | `cdf5122a59d742991292a5180d65b77afe45b6d158b85a34df55d9c03573dcd9` |

For USB installation, run this from the repository root with Android platform tools installed.

```sh
adb install -r releases/PlotRelay-0.1.1-release.apk
```

## Repository layout

- `plotrelay-native/` contains the native Android app.
- `backend/` contains the NestJS API, PostgreSQL integration and visualization catalog.

## Run from source

### Backend

Requires Node.js 20+, pnpm and a running PostgreSQL database.

```sh
cd backend
cp .env.example .env
# Set DATABASE_URL and COINGECKO_API_KEY in .env.
pnpm install
pnpm run build
pnpm run start
```

The API listens at `http://localhost:3000/api` by default.

### Android

Requires JDK 17 and the Android SDK.

```sh
cd plotrelay-native
./gradlew :app:assembleDebug
```

You can also open `plotrelay-native/` in Android Studio and run the `app` module. The default API URL, `http://10.0.2.2:3000/api`, points to the host machine from the Android emulator. For a USB-connected device, run `adb reverse tcp:3000 tcp:3000` and build with `-PapiUrl=http://127.0.0.1:3000/api`. You can also set `-PapiUrl` to your hosted API URL.
