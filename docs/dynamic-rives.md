# Cómo publicar un Rive en PlotRelay

Una vez distribuida la APK con el motor y desplegada la API, los diseños compatibles se dan de alta en [dynamic-rives.json](../backend/src/visualizations/dynamic-rives.json). Ejecuta `npm run build` en `backend` para incluir el JSON y las miniaturas dinámicas habilitadas en `dist`. Ejecutar solo `tsc` omite las imágenes. Verifica que `GET /api/visualization-assets/<id>.png` devuelva HTTP 200 tras desplegar. Cada cambio requiere compilar y desplegar el backend. Subir un archivo a R2 por sí solo no lo publica.

## Alta de un diseño

1. Conserva el proyecto editable en `design/rive-<nombre>/`. Exporta los artboards que declares entre `Card_1x1`, `Card_2x1`, `Card_4x1`, `Card_2x2` y `Card_4x2`. Todos deben compartir los nombres y tipos de propiedades, una instancia predeterminada y el nombre de la máquina de estados. El fotograma inicial debe mostrar los datos.
2. Sube el archivo a la raíz del origen R2 configurado en Android. Usa una clave inmutable por revisión, por ejemplo `volcano-r1.riv`. El límite es 16 MiB. Calcula el hash con `shasum -a 256 volcano-r1.riv`. Guarda la miniatura en `backend/visualizations/dyn-volcano-v1.png` con un máximo de 2 MiB y 2048 px por lado.
3. Duplica la entrada de ejemplo del JSON y sustituye sus valores. Usa un identificador estable como `dyn-volcano-v1` o `seeker-dyn-volcano-v1` de hasta 64 caracteres. Cambia `asset`, `sha256`, `thumbnailUrl`, `machine`, las etiquetas, la fuente y los tamaños. Usa `enabled: true` cuando los archivos estén disponibles. La demo se mantiene desactivada por defecto.
4. Desde `backend`, ejecuta `npm run build && node --test test/dynamic-rives.test.cjs`. Despliega el backend con el JSON compilado y la carpeta de miniaturas. Comprueba `GET /api/visualizations?rive=1` con la cabecera `X-PlotRelay-Build: 3` y abre el catálogo del editor. La ruta `GET /api/market/rive-v1/<id>` requiere la sesión de mercado habitual.
5. Prueba la vista de la app y el widget. En el editor se puede redimensionar libremente. Si falta el tamaño solicitado se usa `recommendedSize` con ajuste proporcional. Para cubrir toda la superficie conviene exportar los cinco formatos.

## Datos y opciones

- `dataSource: "static"` usa los valores de `defaults`. Ejemplo de un campo del registro, `"defaults": {"strings":{"headerTitle":"SOLANA"},"numbers":{"pressurePct":45}}`.
- `news-flash` usa el mint, la cartera o Solana. Entrega `paperTitle`, `tokenSymbol`, `priceDeltaText`, `headlineText`, `sourceText`, `sentimentState` y `tokenLogo`.
- `portfolio` usa `WalletSources.richInsights`. Entrega `headerTitle`, `primaryMetricText`, `secondaryMetricText`, `totalUsd`, `portfolioState` y seis grupos `slotNSymbol`, `slotNValueText`, `slotNState`, `slotNChangePct` y `slotNLogo`. El total corresponde a los activos filtrados por ese servicio. Para la IA usa `scope: "wallet"`.
- Para otras fuentes o cálculos registra un proveedor en [dynamic-rives.ts](../backend/src/visualizations/dynamic-rives.ts). Recibe wallet, mint y pool opcionales. Inyecta servicios adicionales desde el controlador de mercado. Los resultados prevalecen sobre los valores predeterminados. Android añade la hora local en `clockText` si falta.
- Se admiten hasta 64 propiedades por grupo de textos, números finitos, booleanos, colores ARGB o enumeraciones y ocho imágenes. Los nombres admiten letras, cifras y guion bajo, con un máximo de 64 caracteres y sin cifra inicial. Los textos admiten 256 caracteres y las enumeraciones 96. Usa logos HTTPS de coin-images.coingecko.com, assets.coingecko.com o assets.geckoterminal.com.
- `sortOrder` ordena el catálogo de menor a mayor. `collection` añade un filtro. `aiSelectable` habilita propuestas automáticas públicas compatibles con la cartera y `purpose` describe cuándo usarlas. Las carteras vacías conservan su selección específica. Los exclusivos Seeker se filtran por modelo local, independientemente del saldo. Esta comprobación no certifica el hardware.
- `minVersionCode` corresponde a la compilación de Android. El feed acepta `refreshSeconds` de 60 a 86400. Los modos son `static`, `brief` de tres segundos, `ambient` de 1,8 segundos cada diez y `continuous`. El launcher usa una captura estática y su calendario de actualización habitual.

## Revisiones y fallos

Conserva el ID mientras el contrato sea compatible. Incrementa `revision`, cambia `asset` y `sha256` y guarda el par anterior en `previous` con las claves `asset` y `sha256`. Android conserva archivos por hash y puede recuperar esa revisión desde caché o R2 si falla la nueva. Ambas deben aceptar la misma máquina, tamaños y datos. Si cambia el contrato usa un ID nuevo. Mantén los objetos anteriores disponibles.

Para retirar un diseño conserva su definición con `enabled: false`. El catálogo lo oculta y la próxima respuesta deshabilita el renderizado. La miniatura puede seguir visible. Sin conexión puede persistir una captura anterior. Para revertir restaura la definición y el hash conocidos. Los clientes antiguos pueden encontrar IDs desconocidos en publicaciones compartidas.

## Prueba en emulador

Con las APK debug y androidTest instaladas, ejecuta desde la raíz `node backend/test/dynamic-device.cjs`. En otra terminal ejecuta lo siguiente con el emulador seleccionado en ANDROID_SERIAL.

```sh
adb reverse tcp:38129 tcp:38129
adb shell am instrument -w -e dynamicDevice true -e class 'com.example.plotrelay.DynamicRiveTest#liveCatalogAndRollback' com.plotrelay.guido.test/androidx.test.runner.AndroidJUnitRunner
adb reverse --remove tcp:38129
```

Detén el servidor de prueba. Genera un ID distinto en cada arranque, usa noticias simuladas y descarga el archivo real de News Flash desde R2. Comprueba el ViewModel del feed, el cambio de tamaño, la recuperación ante un hash erróneo y la desactivación. La prueba separada `renderBackendFixture` requiere `dyn-frame.json` y `dyn-news-demo-v1.riv` en la caché de la app debug.
