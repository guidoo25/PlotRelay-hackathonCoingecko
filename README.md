# PlotRelay

PlotRelay turns Solana wallet and market data into interactive mosaics and Android home-screen widgets. The app uses Kotlin, Jetpack Compose, Rive and Solana Mobile Wallet Adapter. Market data comes from CoinGecko through a NestJS backend.

## Install and try PlotRelay

1. On an Android 8.0 or newer device, [download the signed PlotRelay APK](releases/PlotRelay-0.1.1-release.apk?raw=true).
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
