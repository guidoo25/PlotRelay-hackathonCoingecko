# Selección de activos en PlotRelay

Revisión local del 13 de diciembre de 2026. Incluye el gráfico clásico, dos componentes de compra, las variantes Seeker y tres diseños dinámicos. Trade Radar queda fuera. La disponibilidad Seeker sigue dependiendo del dispositivo.

Los límites indican cuántos activos permite elegir el editor. Una tarjeta pequeña puede mostrar menos. Las cotizaciones y la cobertura de cada métrica dependen de CoinGecko. Las metas de precio sirven para seguimiento. Las variaciones de cartera son estimaciones sobre posiciones actuales.

## Buscar sin saldo (28)

Se puede consultar un mint de Solana aunque la wallet no lo tenga.

| Diseño | Selección máxima | Función |
| --- | --- | --- |
| `classic` | 1 | Precio e historial del activo o pool |
| `balance-v1` | 1 | Proporción de compras y ventas en 24 h |
| `order-flow-grid-v1` | 6 | Presión compradora y vendedora de la última hora |
| `news-flash-v1` | 1 | Noticias vinculadas al token |
| `alchemist-potion-shelf-v1` | 12 | Puntuación y liquidez de cada token |
| `crowd-hype-v1` | 1 | Actividad del token |
| `lantern-pulse-v1` | 12 | Variación en 24 h |
| `liquidity-garden-v1` | 12 | Profundidad de liquidez |
| `price-fairness-v1` | 1 | Precio del pool frente a la referencia |
| `safety-shield-v1` | 1 | Señales de riesgo |
| `token-pulse-reactor-v1` | 1 | Actividad de mercado |
| `token-pulse-tug-of-war-v1` | 1 | Presión de compras y ventas |
| `token-sentiment-stage-v1` | 1 | Sentimiento estimado |
| `trade-desk-v1` | 1 | Precio y diferencial |
| `whale-lake-v1` | 6 | Concentración y flujo de operaciones |
| `whale-share-v1` | 6 | Porcentaje de los mayores holders |
| `whale-bridge-v1` | 6 | Concentración y presión de venta |
| `contract-breaker-v1` | 1 | Autoridades y riesgos del contrato |
| `contract-printer-v1` | 1 | Informe de seguridad de un contrato |
| `token-pet-v1` | 1 | Evolución del token y distancia al máximo |
| `token-holders-stadium-v1` | 1 | Evolución del número de holders |
| `token-liquidity-diver-pov-v1` | 1 | Profundidad del pool y riesgo de salida |
| `price-target-ascent-v1` | 1 | Progreso del escalador hacia la meta |
| `price-target-darkroom-v1` | 1 | Revelado de la imagen hacia la meta |
| `seeker-conch-v1` | 1 | Noticias del activo |
| `dyn-news-demo-v1` | 1 | Noticias por mint |
| `dyn-market-heartbeat-v1` | 1 | Antigüedad de la última operación |
| `dyn-duck-desk-v1` | 6 | Antigüedad de operaciones por activo |

## Filtrar posiciones reales (15)

Solo se pueden elegir posiciones valoradas de la wallet. Sin selección se aplica el orden automático.

| Diseño | Selección máxima | Función |
| --- | --- | --- |
| `orbit-assets-v1` | 3 | Saldo total y tres posiciones principales |
| `orbit-multi-v1` | 12 | Distribución de las posiciones |
| `orbit-halo-v1` | 12 | Peso de cada activo |
| `orbit-radar-v1` | 5 | Rendimiento de posiciones |
| `portfolio-honeycomb-v2` | 5 | Composición en celdas |
| `mirror-aquarium-v1` | 6 | Tamaño proporcional al peso en cartera |
| `wallet-clock-v1` | 4 | Saldo total y cuatro activos |
| `wallet-dna-v1` | 12 | Composición y movimientos de la selección |
| `depth-cockpit-panel-v1` | 4 | Importe de la posición frente a reservas |
| `pnl-banquet-v1` | 12 | Variación de cartera por categoría |
| `pnl-smoke-table-v2` | 12 | Contribución por categoría en 24 h |
| `portfolio-arrivals-v1` | 4 | Saldo y movimientos de las posiciones |
| `pnl-smoke-table-7d-v1` | 12 | Contribución semanal estimada |
| `pnl-ranch-v1` | 12 | Contribución de las posiciones por categoría |
| `pnl-sushi-belt-v1` | 12 | Contribuciones proporcionales de cartera |

## Datos de la wallet (16)

La fuente determina las posiciones que participan. No se sustituye la cartera por una lista de mercado.

| Diseño | Selección máxima | Función |
| --- | --- | --- |
| `prism-yield-v1` | — | Delegación nativa de SOL y recompensa disponible |
| `pnl-two-layer-tide-v1` | — | Variación estimada de posiciones en 24 h |
| `pnl-honeycomb-v1` | — | Balance de posiciones con variación positiva |
| `trade-harvest-v1` | — | Activos que suben o bajan en cartera |
| `gm-rekt-clock-v1` | — | Reloj con variación ponderada de las posiciones cuando hay wallet |
| `wallet-protection-v1` | — | Riesgo de los activos principales |
| `xray-wallet-v1` | — | Saldos agrupados por importe |
| `pnl-segmented-ring-v1` | — | Distribución de ganancias y pérdidas estimadas |
| `pnl-tide-eye-v1` | — | Variación del valor de las posiciones |
| `peg-parity-v1` | — | Impacto de la desviación de stablecoins sobre el saldo |
| `peg-caliper-v1` | — | Desviación e impacto monetario en la cartera |
| `contract-passport-board-v1` | — | Evaluación de los contratos de las posiciones principales |
| `pnl-marina-days-v1` | — | Historial estimado de cartera en 15 días |
| `pnl-neighborhood-days-v1` | — | Variación diaria de cartera |
| `portfolio-gap-builder-v1` | — | Descubrimiento personalizado según la composición real |
| `seeker-reactor-v1` | — | Saldos de SOL y SKR |

## Descubrimiento automático (11)

La API elige los resultados del mercado sin consultar una wallet.

| Diseño | Selección máxima | Función |
| --- | --- | --- |
| `rwa-spread-v1` | — | Precios de acciones frente a referencias |
| `hot-pools-marquee-v1` | — | Pools activos en cinta |
| `hot-pools-toaster-v1` | — | Movimientos recientes de pools |
| `launchyard-v1` | — | Evolución de nuevos pools |
| `departure-board-v1` | — | Lanzamientos recientes |
| `hot-pools-grill-v1` | — | Pools activos en parrilla |
| `hot-pools-poker-v1` | — | Pools activos en mesa de cartas |
| `sector-race-v1` | — | Rendimiento relativo de sectores |
| `buy-radar-sonar-v1` | — | Candidatos por liquidez y presión compradora |
| `seeker-observatory-v1` | — | Pools destacados |
| `seeker-lighthouse-v1` | — | Oportunidades de mercado |

## Acciones compatibles (3)

La API ofrece NVDAx, TSLAx, GOOGLx y MSTRx.

| Diseño | Selección máxima | Función |
| --- | --- | --- |
| `rwa-gecko-vault-v1` | 1 | Cotizaciones y antigüedad por emisor |
| `rwa-ticker-relay-v1` | 1 | Comparación de emisores |
| `rwa-vu-console-v1` | 1 | Diferencias entre cotizaciones |

## Flujo de compra (2)

El activo lo recibe de la vista previa de compra.

| Diseño | Selección máxima | Función |
| --- | --- | --- |
| `buy-fairness-v1` | — | Precio justo en la vista previa de compra |
| `buy-hero-panel-v1` | — | Resumen de compra |
