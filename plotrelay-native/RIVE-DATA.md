# Datos para las visualizaciones Rive

## Fuente por tarjeta

| Fuente | Qué se guarda en el panel | Cómo se resuelve |
| --- | --- | --- |
| **Cartera automática** | `portfolioWallet`, la dirección pública elegida al editar | La wallet conectada o una dirección pública abierta en Explorar. El backend aplica el criterio de la visualización, como los principales activos por valor en USD. |
| **Un token elegido** | `tokenMint` y, para las variantes de pulso, el intervalo `5M`, `1H` o `24H` | El usuario puede elegir un activo de la cartera o buscar un token de Solana por símbolo o mint. La dirección mint identifica el activo y el símbolo sirve como etiqueta. Este modo puede seguir tokens fuera de la cartera. |
| **Varios tokens elegidos** | Lista ordenada de mints en el spec de la tarjeta | El orden define `slot1`, `slot2` y siguientes. El límite depende del número de espacios de la visualización. Los espacios sobrantes se muestran vacíos. |

Hoy el editor ya guarda `portfolioWallet` en las visualizaciones compatibles y `tokenMint` al elegir un activo individual de una cartera explorada. La selección múltiple y el selector de token e intervalo para las variantes de pulso quedan por integrar. El [selector actual](app/src/main/java/com/example/plotrelay/presentation/editor/WalletAssetPicker.kt) cambia un gráfico individual a una gráfica de precio. El futuro selector de Pulso debe guardar la fuente y conservar la visualización elegida.

Guarda la fuente en el spec de la tarjeta para que el editor, el feed, Guardados y cada widget fijado consulten la misma selección. Al abrir un panel guardado, usa su fuente persistida. Sigue siendo posible cambiarla desde el editor.

## Del backend al ViewModel

1. El repositorio resuelve la ruta a partir de la fuente persistida. Las visualizaciones de cartera usan [`WalletPanelSource`](app/src/main/java/com/example/plotrelay/data/wallet/WalletPanelModels.kt). Para un token de Pulso usa `GET /api/market/tokens/{mint}/pulse?timeframe=1H`. El [backend de mercado](../backend/src/market/market.module.ts) consulta CoinGecko con la clave del servidor.
2. En Kotlin, un mapper de la familia de visualizaciones convierte la respuesta en un estado tipado. Valida rangos, conserva el orden de los tokens y trata los datos ausentes como tales. Carga los logos de URLs HTTPS admitidas y reutiliza la caché de imágenes de [`WalletSessionData`](app/src/main/java/com/example/plotrelay/data/repository/WalletSessionData.kt). Para Pulso, el repositorio debe usar una ruta de token propia y almacenar por servidor, mint e intervalo. La implementación actual de `panelSource` interpreta las rutas generales como carteras.
3. Aplica ese mismo estado a una instancia del ViewModel Rive en la app y en el [renderizador del widget](app/src/main/java/com/example/plotrelay/data/wallet/WalletWidgetFrames.kt). Escribe los campos según su tipo y vincula las imágenes como assets de Rive. En la app, deja correr la máquina de estados cuando la tarjeta está visible. Para el widget, aplica los datos, avanza la máquina hasta que refleje los estados y captura un bitmap a las dimensiones de esa instancia. Las consultas se hacen al cargar, cambiar la fuente o refrescar los datos. La animación consume el último estado recibido.

## Contrato de Pulso

Reactor y Ring comparten el ViewModel `TokenPulseData`. Cambiar de variante conserva el mint, el intervalo y la respuesta de mercado. El [servicio TokenPulse](../backend/src/market/token-pulse.service.ts) ya expone los campos siguientes.

| Tipo | Campos que recibe Rive |
| --- | --- |
| Texto | `tokenSymbol`, `gtScoreText`, `timeframeText`, `clockText`, `liquidityText`, `mcapRatioText`, `buysText` y `sellsText`. El reloj del API está en UTC. Kotlin puede formatear la hora local del dispositivo para mostrarla. |
| Número, 0–100 | `liquidityRatioPct` y `buyPressurePct`. La geometría usa porcentajes acotados. La etiqueta del ratio puede mostrar valores reales superiores a 100 %. |
| Booleano | `isLowLiquidity` cuando el pool tiene menos de USD 15 000 en reservas o el ratio es inferior al 1 %. `isHeavyDump` cuando las compras representan menos del 35 % de las operaciones del periodo. |
| Imagen | `tokenLogo`, cargado desde `imageUrl` en el backend. Si falta, usa el símbolo como identificación. |

El endpoint devuelve `hasLiquidityRatio` y `hasTradePressure`. El mapper debe distinguir esos casos del 0 % real, usar las etiquetas de dato ausente y evitar mostrar como medidos una dirección de mercado o un nivel de líquido sin respaldo. Los textos y logos predeterminados del archivo Rive son datos de muestra para la vista previa. Las variantes de Pulso aún tienen pendiente el binario firmado y la conexión a los renderizadores Kotlin.

## Variantes Seeker

La IA genera IDs públicos para cualquier cartera. En modo automático Android adapta Buy Radar a Seeker Lighthouse y Hot Pools Marquee a Seeker Observatory solo cuando el modelo local es Seeker y el archivo está disponible. Reactor se elige manualmente. Tener SKR no concede acceso. El filtro local de modelo no es una certificación criptográfica de hardware.

Lighthouse comparte `market/pools/buy-radar` con Buy Radar, usa el primer resultado y apaga la luz si la lista está vacía. Observatory usa el volumen de seis horas de `market/pools/hot-marquee`. Reactor toma el valor USD de SKR y SOL de `market/wallets/:address`.

En modo automático y en Noticias, Seeker Conch puede sustituir a News Flash en Seeker. Ambos consultan `market/news-flash` con el mismo selector de token o cartera. En otros teléfonos, el catálogo y los paneles compartidos muestran las cuatro miniaturas locales con candado sin cargar los binarios exclusivos.

## Dynamic Rive publishing

See [the server registry, publishing steps and compatibility limits](../docs/dynamic-rives.md).
