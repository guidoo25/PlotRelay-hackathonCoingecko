# PlotRelay Android

App nativa en Kotlin y Jetpack Compose para crear, explorar y fijar en el Home Screen mosaicos financieros interactivos de Solana con Rive y CoinGecko.

## Requisitos

- JDK 17
- Android SDK (API 35/36)

## Compilar y ejecutar

```sh
./gradlew :app:assembleDebug
```

El APK debug se genera en `app/build/outputs/apk/debug/app-debug.apk` (`applicationId: com.plotrelay.guido`).

## Seeker Connect

Para la migración de la versión 0.1.2 se generó la plantilla con `npx solana-mobile@latest create plotrelay-seeker-base -t kotlin-compose-minimal`. Se adaptaron el catálogo de Gradle, el cliente de wallet y los componentes Compose a la aplicación existente. La primera versión de Android usó como referencia [solana-kotlin-compose-scaffold](https://github.com/solana-mobile/solana-kotlin-compose-scaffold/tree/f47072be1787baf511adc668b6d36f7c3dab1080).

El login y Jupiter usan Solana Mainnet. La autorización de Seeker Connect se conserva en memoria y se elimina al cerrar sesión. En un Seeker con wallet certificada, verifica el botón del SDK y la apertura directa. En otro Android con Phantom, verifica la firma del mensaje de acceso y el regreso al feed.

## Servidor de desarrollo

- En **emulador Android**, usa `-PapiUrl=http://10.0.2.2:3000/api` para conectar con una API local.
- Para apuntar a otro servidor:

```sh
./gradlew :app:assembleDebug -PapiUrl=https://tu-servidor/api
```

## Recursos de la versión pública

La versión 0.1.3 usa la API alojada indicada en `gradle.properties`. Los proyectos de diseño y los archivos de animación independientes se mantienen fuera de Git. La APK firmada incluye los recursos de inicio y compra. Si compilas sin ellos, el inicio usa su vista estática y la compra puede mostrar controles nativos.

Para usar tu propio origen de animaciones configura `-PriveAssetsBaseUrl=https://tu-dominio` y `RIVE_ASSETS_CLIENT_TOKEN` en tu entorno. También puedes usar `riveAssetsClientToken` en `plotrelay-native/rive-client.properties`, ignorado por Git. La credencial de lectura se incorpora al cliente. Nunca uses credenciales de escritura, firma o administración en esta propiedad.
