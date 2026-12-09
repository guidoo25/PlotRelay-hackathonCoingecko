# PlotRelay Android

App nativa en Kotlin y Jetpack Compose para crear, explorar y fijar en el Home Screen mosaicos financieros interactivos de Solana con Rive y CoinGecko.

## Requisitos

- JDK 17
- Android SDK (API 35/36)

## Compilar y ejecutar

```sh
./gradlew :app:assembleDebug
```

El APK debug se genera en `app/build/outputs/apk/debug/app-debug.apk` (`applicationId: xyz.plotrelay.nativeapp`).

- En **emulador Android**, la app apunta por defecto a `http://10.0.2.2:3000/api`.
- Para apuntar a otro servidor:

```sh
./gradlew :app:assembleDebug -PapiUrl=https://tu-servidor/api
```
