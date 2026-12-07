# PlotRelay Android nativo

Migración de la aplicación Flutter a Kotlin y Jetpack Compose. La interfaz toma como referencia las pantallas de `plotrelay/lib` y las capturas proporcionadas por el autor. La API es el backend NestJS existente en `backend`.

La [guía de datos para Rive](RIVE-DATA.md) describe las fuentes por tarjeta y el contrato entre el backend, Kotlin y el ViewModel de cada visualización.

## Compilar

Requiere JDK 17 y Android SDK con plataforma 36.

```sh
./gradlew :app:assembleDebug
./gradlew :app:lintDebug
```

La APK de desarrollo se genera en `app/build/outputs/apk/debug/app-debug.apk`. El applicationId es `xyz.plotrelay.nativeapp`.

La URL predeterminada es `http://10.0.2.2:3000/api` para el emulador. Para un teléfono se puede configurar la dirección del backend en el diálogo de configuración o al compilar.

```sh
./gradlew :app:assembleDebug -PapiUrl=https://tu-servidor/api
```

## Estado y navegación

`PanelBloc` recibe eventos y expone `StateFlow<PanelState>`. Las pantallas observan sus snapshots y delegan autenticación, lectura, publicación e interacciones. `PanelRepository` adapta los contratos JSON existentes, incluidos `charts`, `blocks`, `cells`, `miniChart`, `split` y `splitRatio`.

Las pantallas incluyen login, feed con carrusel y acciones, guardados, comunidad, perfil, detalle, comentarios y editor. El editor conserva mosaicos, disposiciones asimétricas, divisiones, materiales, paletas, grosor, stickers y catálogos. El generador de borradores usa las reglas locales de la versión Flutter.

La navegación sin cuenta abre la vista de demostración con paneles y series de ejemplo. Esa vista no representa un portafolio real. La conexión de wallet usa Mobile Wallet Adapter y una firma del desafío del mismo backend. Requiere una wallet Android compatible. Los botones de marcas conservan el aspecto del login original; la integración de firma de esta app es Solana MWA.

## Widget de inicio

`PlotRelayMosaicRenderer`, `PlotRelayPriceWorker`, el XML del widget y sus recursos proceden de la implementación Android usada por Flutter. El provider usa `AppWidgetProvider` y preferencias nativas. El pin guarda una imagen inicial y el spec, y WorkManager actualiza los datos. Se conservan la actualización manual, el trabajo periódico, las distribuciones, las texturas, los stickers y el enlace `plotrelay://panel/:id`.

El renderer incorpora una entrada de dibujo adicional para el carrusel de la app, con dimensiones de celda y fondo de la interfaz Flutter. La ruta de dibujo del widget conserva sus dimensiones originales.

## Procedencia

La base Android y el patrón de conexión se adaptaron del scaffold oficial `solana-mobile/solana-kotlin-compose-scaffold`, revisión `f47072be1787baf511adc668b6d36f7c3dab1080`. Se actualizaron Gradle, Compose y el cliente MWA. Se emplean ViewModel y StateFlow para el patrón de eventos solicitado.

El logo es `app/src/main/assets/exec-8394d426-b635-4834-85ca-ef006bbc8099.png`. La licencia de Manrope se incluye en `app/src/main/assets/licenses`.

## Verificación

Se comprobaron compilación debug, Android Lint y renderizado en emulador. También se instaló un widget en el launcher. La firma con una wallet física y un pago real requieren una prueba adicional. Las diferencias visuales deben revisarse contra Flutter en el mismo tamaño de dispositivo.

## Idioma y chat de paneles

La app ofrece inglés y español mediante `LanguageBloc`, eventos `Select` y un `StateFlow<LanguageState>`. El primer inicio utiliza el idioma del dispositivo cuando está soportado y elige inglés como alternativa. El selector está en el login, en ajustes y en el editor. La elección se guarda y se aplica sin recrear el estado de los paneles. Los recursos están en `res/values` y `res/values-es`. `Intl` usa NumberFormat y DateTimeFormatter para números y fechas. El widget vuelve a dibujar sus etiquetas con los datos guardados cuando están disponibles.

`AgentChatSheet` comparte el mismo chat entre feed y editor. `AgentChatBloc` gestiona texto, mensajes, generación y opciones. El compositor se expande al enfocarse y alterna sugerencias. Permite adjuntar texto o JSON de hasta 16 KB y solicitar dictado al servicio de voz de Android. Think añade un bloque de resumen de cambios. Deep Search consulta la búsqueda de pools del backend. La generación del spec usa reglas locales y permite abrir el resultado en el editor.

Las pruebas `LanguageBlocTest` cubren persistencia del idioma, recursos, formateo y cambio de las etiquetas del renderer. Pueden ejecutarse con `:app:connectedDebugAndroidTest` o con AndroidJUnitRunner sobre el paquete de pruebas instalado.

## Catálogos y efectos del gráfico

El catálogo incluye 40 stickers y 11 texturas descargadas, disponibles dentro del APK. El selector ofrece categorías de subidas, pérdidas, personajes y efectos. Los stickers automáticos se sortean según el movimiento de la serie y permanecen fijos durante la animación. El chat no elige stickers. Una selección manual permite anclar un sticker al máximo, al mínimo, al último punto o moverlo libremente y cambiar su tamaño.

El editor añade efectos de fuego, radioactividad y electricidad. La vista nativa anima datos y bitmaps ya cargados, sin peticiones de mercado por fotograma. Respeta las animaciones desactivadas en Android. El widget de inicio muestra una imagen estática del efecto.

Las texturas conservan su color original y se aplican al área o las barras, con un borde de color para distinguir la serie. Los archivos y las atribuciones están documentados en `../backend/CHART-ASSETS.md`. `ChartMaterialsTest` comprueba catálogos offline, fotogramas de animación, anclajes y separación del compositor del chat.

## Visualizaciones Rive

En el editor, «Visualizaciones» ofrece «Balanza animada» y «Clásica». La balanza selecciona la métrica de operaciones en 24 horas y representa el porcentaje de compras frente a ventas del pool elegido. Un pool sin operaciones o con datos ausentes muestra un estado sin datos. Cambiar a otra métrica restaura la vista clásica. El backend conserva `visualization` dentro del spec y expone el catálogo en `/api/visualizations`.

`PlotRelayApplication` inicializa el runtime oficial `app.rive:rive-android:11.17.1`. `BalancePanel` carga el archivo exportado por Rive y actualiza `BalanceData.buyShare`. La cuenta de exportación incluye una breve pantalla de marca de Rive. En la app, cada celda del mosaico usa su tamaño real y un componente independiente; el renderer y las vistas comparten el cálculo de posiciones, divisiones y proporciones. Se evita estirar la imagen del widget para rellenar las tarjetas de la app.

El widget conserva el renderizado estático y carga la posición de la balanza correspondiente al porcentaje redondeado. Los fotogramas proceden del mismo diseño Rive. `BalanceIntegrationTest` verifica datos, carga del runtime, persistencia del layout, las diez distribuciones y sus divisiones, y una captura de mosaicos de dos y cuatro celdas.

### Visualizaciones en el launcher

La balanza usa los conteos de compra y venta disponibles. El prisma redibuja los datos de staking guardados en el panel. Órbita, Constelación, Halo, Radar y Panal usan capturas de demo incluidas en la app. Si una de estas seis visualizaciones ocupa todo el widget, el renderer crea una imagen cuadrada. El launcher muestra imágenes que se actualizan al refrescar. Al tocar el widget, se abre el panel en la app.
