# Actualización de cotizaciones

Android consulta la cotización principal y las comparaciones cada 30 segundos con la vista activa. La cotización principal sustituye la columna del mismo importe. La referencia se consulta cada 60 segundos y los indicadores cada 120. Al cambiar el importe o volver al primer plano se solicita una nueva cotización.

El backend lee SWAP_REFRESH_SECONDS en cada respuesta de cotización. Admite enteros de 30 a 300 y usa 30 por defecto. Para alargar el intervalo hay que actualizar la variable del servicio y reiniciarlo. El ajuste se aplica tras la siguiente respuesta válida y no modifica las consultas de CoinGecko.

## Despliegue

Publicar primero el backend y luego Android. Las versiones anteriores que omiten X-PlotRelay-Quote siguen solicitando cotizaciones individuales. La aplicación nueva funciona con el backend anterior, pero el servidor anterior no comparte consultas ni envía intervalos. Usar el mismo encabezado en cualquier proxy y evitar almacenar estas respuestas en la CDN.

- preview comparte hasta 5 segundos.
- comparison comparte hasta 30 segundos.
- live solicita una cotización individual antes de abrir la wallet. Si baja el importe o el mínimo, el usuario debe revisar la actualización.
- El caché y las solicitudes en curso se agrupan por mints, importe en unidades mínimas y tolerancia. No se almacenan transacciones.
- Sin ruta reconocida, la combinación se bloquea durante 120 segundos. Un 429 pausa las llamadas a Jupiter desde 30 segundos con espera exponencial y respeta Retry-After. El usuario puede volver a pedir la vista previa. No se reintentan automáticamente las firmas.

## Observación

Los registros Market usage muestran los contadores por proceso cada minuto. Jupiter informa de solicitudes de cotización, swaps, aciertos de caché, consultas agrupadas, límites y llamadas evitadas. CoinGecko informa de llamadas en la ventana por minuto y en el día UTC. Son contadores de solicitudes, no facturas de los proveedores.

Los procesos no comparten memoria. Sumar los contadores de todas las réplicas para estimar el tráfico. Reiniciar una réplica borra sus contadores y caché. Los límites de Jupiter pueden alcanzarse con muchos importes diferentes.

Ejecutar npm run build y luego node --test test/jupiter-refresh.test.cjs test/trade-comparison.test.cjs en backend.
