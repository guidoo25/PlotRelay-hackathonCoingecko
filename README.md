# PlotRelay

Mosaicos interactivos de mercado y portafolio en Solana para Android (Kotlin + Jetpack Compose + Rive + Widgets) con backend NestJS, PostgreSQL y CoinGecko API.

## Estructura

- `backend/` — API NestJS + TypeORM (PostgreSQL) + integración CoinGecko y catálogo de visualizaciones Rive.
- `plotrelay-native/` — App nativa Android (Kotlin, Jetpack Compose, Mobile Wallet Adapter, Rive, AppWidgets).

## Cómo ejecutar en local

### 1. Backend

Requiere Node.js 20+, `pnpm` y PostgreSQL corriendo (`plotrelay`).

```sh
cd backend
cp .env.example .env
# Configura DATABASE_URL y COINGECKO_API_KEY en .env
pnpm install
pnpm run build
pnpm run start
```

El servidor escucha por defecto en `http://localhost:3000/api`.

### 2. App Android

Requiere JDK 17 y Android SDK.

```sh
cd plotrelay-native
./gradlew :app:assembleDebug
```

O abre la carpeta `plotrelay-native/` en Android Studio y ejecuta el módulo `app`:
- En emulador Android se conecta automáticamente a `http://10.0.2.2:3000/api`.
- En dispositivo físico por USB usa `adb reverse tcp:3000 tcp:3000` o pasa `-PapiUrl=https://tu-servidor/api`.
