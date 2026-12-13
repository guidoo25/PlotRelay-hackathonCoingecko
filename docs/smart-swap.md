# Registradora de compra en PlotRelay

La vista incluye un Rive de diseño privado y una copia compilada para Android en `app/src/main/assets/buy-hero-panel-v2.riv`. Se mantiene el artboard `Buy Hero Panel`, la máquina `Buy Terminal` y el ViewModel `BuyHero`. Los demás artboards siguen disponibles para el mosaico. La vista de compra usa la copia local para que los eventos y las propiedades nuevas coincidan con la APK. La versión anterior de R2 se conserva para los clientes anteriores.

## Qué muestra cada pestaña

- **24 h** muestra la variación del token. Si la API no ofrece el dato se usa el de la cartera. Una variación desconocida aparece como un guion.
- **Precio** abre la vista y muestra el coste efectivo de la ruta de Jupiter frente a la referencia de CoinGecko. La comparación del pool se mantiene aparte. El precio de la ruta en USD se calcula multiplicando los USDC indicados por la tasa USD de USDC y dividiendo el resultado por los tokens estimados. La diferencia en dólares resta del gasto el valor de esos tokens a precio de referencia. El mismo cálculo con la cantidad mínima permite ver el efecto del deslizamiento. Si falta una tasa reciente se indica la hipótesis de paridad. Las cifras no incluyen la comisión de red.
- **Seguridad** presenta GT Score, permisos de emisión y congelación y concentración en los diez mayores titulares. Se destacan permisos presentes, una concentración de al menos el 50 %, un GT Score inferior a 40 o una alerta de venta del proveedor. Son criterios de presentación. No certifican seguridad ni determinan si un activo es apropiado para el usuario.
- **Liquidez** muestra las reservas de un pool destacado por CoinGecko, el volumen y las operaciones de 24 h con la dirección de compra y venta relativa al token. Las monedas del cajón representan reservas positivas inferiores a 15 000 USD, desde 15 000 USD y desde 100 000 USD. Si faltan reservas no se muestran monedas. La última operación se refiere al token, puede pertenecer a otro pool y se señala si supera 15 minutos.

El comparador de 10, 50, 100 y 500 USDC se activa al entrar en Precio. Usa la cotización actual cuando el importe coincide y solicita las otras de forma secuencial. Al cambiar el importe o volver a entrar se reutilizan las muestras de los últimos 30 segundos. Son indicativas y no se utilizan para firmar. La simulación local no consulta Jupiter.

## Puesta en servicio

Compilar y desplegar el backend para habilitar `GET /api/market/tokens/:address/trade-insights`. Usa la sesión de mercado existente, la caché de CoinGecko y la clave del servidor. No requiere migraciones. Si esta ruta aún no existe, Android intenta recuperar GT Score, reservas y volumen del token mediante la ruta de pulso. Se excluyen los indicadores de permisos de los servidores anteriores por su ambigüedad. La ausencia de datos no equivale a permisos revocados.

En una copia interna con el proyecto de diseño, el CLI de Rive permite regenerar el binario. El repositorio público omite los recursos privados. Si la app no puede cargar la animación, muestra los datos y controles en Compose.

```sh
rive design/rive-buy-hero-panel --verify
rive design/rive-buy-hero-panel --publish=local
cp design/rive-buy-hero-panel/build/buy-hero-panel-v2.riv plotrelay-native/app/src/main/assets/
```

Las pruebas de mercado están en `backend/test/trade-comparison.test.cjs`. En Android, `TradePreviewTest` comprueba los toques, la aritmética y la correspondencia de la cotización. El argumento de instrumentación `-e liveTrade true` prueba una cotización real de lectura sin proporcionar una wallet para firmar.
