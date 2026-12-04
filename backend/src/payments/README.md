# Pagos en la API de PlotRelay

Esta funcionalidad se ejecuta dentro del mismo AppModule, proceso NestJS, puerto, autenticación de wallet y PostgreSQL del backend existente. Las rutas comienzan por `/api/payments`.

Utiliza los SDK oficiales `@solana/pay` y `@solana/kit`. CoinGecko proporciona el precio de USDC en la moneda de la compra. El backend fija ese importe durante 15 minutos y redondea hacia arriba a seis decimales. Rechaza precios con más de diez minutos de antigüedad. El creador autenticado de la orden es el destinatario comercial, y el enlace incluye un reference único y el UUID de la orden como memo.

## Configuración

```sh
pnpm install
npm run build
npm run migrate
npm start
```

Configurar `COINGECKO_API_KEY` y `COINGECKO_PLAN` como en el módulo de mercado. Los precios mostrados en la interfaz deben atribuirse a CoinGecko.

- `SOLANA_NETWORK` admite `devnet` (predeterminado) o `mainnet-beta`.
- `SOLANA_PAYMENT_RPC_URL` debe corresponder a esa red. Sin configurar, se elige el RPC público de la red indicada.
- El mint USDC se selecciona por red. Devnet utiliza el token de prueba de Circle.
- `JUPITER_API_KEY` es opcional para las cuotas públicas limitadas de Jupiter. Configurarlo para mayor capacidad y mantenerlo en el servidor.
- `SOLANA_RPC_URL` sigue siendo el RPC de consulta de tenencias del módulo de beneficios. Configurarlo para la red deseada de esas campañas.

## Crear y pagar

`POST /api/payments` requiere la sesión Bearer existente. Ejemplo de cuerpo del comercio.

```json
{
  "idempotencyKey": "b8cf4bd5-6fa5-486a-8185-e7d6c27b2261",
  "label": "Café Central",
  "amount": "8.00",
  "currency": "eur"
}
```

Monedas admitidas USD, EUR, GBP, CAD, AUD, MYR, NGN y PHP, enviadas en minúsculas. `amount` es una cadena decimal positiva de hasta dos decimales.

La respuesta incluye `solanaPayUrl`, `usdcAmountRaw`, `exchangeRate`, `reference`, `expiresAt`, `network` y `status`. El cliente abre la URL en una wallet compatible o la convierte en QR. Un enlace NFC puede abrir la página de compra que muestre esta orden. Repetir la creación con la misma clave devuelve la misma orden; cambiar la compra con esa clave devuelve HTTP 409.

`GET /api/payments/:id` consulta el estado públicamente. La URL es compartible como una solicitud de pago y no incluye el portafolio del cliente.

El cliente firma y envía el pago en su wallet. Después llama a `POST /api/payments/:id/confirm` con `{ "signature": "FIRMA_DE_TRANSACCION" }`. El SDK valida el importe, destinatario, mint, reference y memo con finalización finalized. El backend comprueba la ventana temporal del pago antes de guardarlo. Puede confirmarse después del vencimiento si se pagó dentro de la ventana. Las firmas son únicas y confirmar de nuevo la misma transacción es idempotente. El resultado confirmado es `status: paid`.

## Pagar usando otro token

Jupiter opera en mainnet-beta. La conversión tiene dos pasos autorizados por el usuario. El intercambio envía USDC a la wallet del comprador y después el comprador paga al comercio con la URL Solana Pay.

1. Llamar a `POST /api/payments/:id/swap` con sesión del comprador y `{ "inputMint": "MINT_SOLANA", "amountRaw": "100000000" }`. Las unidades son atómicas del token de entrada. Para SOL se usa el mint wrapped SOL `So11111111111111111111111111111111111111112`.
2. La API devuelve la cotización de Jupiter, su transacción sin firmar, `swapId`, vencimiento local de 30 segundos y el importe USDC requerido. Rechaza cotizaciones sin transacción o con salida estimada insuficiente. Esa cotización refleja la liquidez para el importe solicitado. La salida final puede variar con el slippage y requerir completar saldo antes del pago.
3. Mostrar importe, fees y cotización al comprador, quien firma `quote.transaction` mediante su wallet. El SDK de wallet debe conservar el mensaje y cualquier firma adicional del proveedor.
4. Llamar a `POST /api/payments/:id/swap/execute` con `{ "swapId": "UUID", "signedTransaction": "BASE64" }` y la misma sesión. El backend verifica que el mensaje firmado coincida con el de la cotización antes de enviarlo a Jupiter. Una respuesta Success del swap todavía requiere el pago separado al comercio.
5. Pagar con `solanaPayUrl` y confirmar la firma de ese pago.

El comprador elige el importe del token de entrada. La estimación automática del importe exacto, el intercambio y pago atómicos, la interfaz de caja, los canjes de campañas y el resumen semanal requieren trabajo adicional. El servidor no mantiene claves privadas de usuarios ni firma movimientos.

## Verificación

`npm run build` y `node --test test/payments.test.cjs test/perks.test.cjs test/challenges.test.cjs`.

Las pruebas HTTP usan esquemas PostgreSQL temporales aislados y proveedores de mercado/confirmación simulados. Verifican autenticación, conversión fiat, creación concurrente idempotente, datos del enlace SDK, tipos de cambio vencidos, restricciones de red, rechazo de mensajes de swap alterados y confirmación concurrente. La prueba no mueve fondos ni sustituye una prueba completa firmada en una wallet.

Referencias oficiales

- https://docs.solanapay.com/
- https://developers.jup.ag/docs/swap/order-and-execute
- https://docs.coingecko.com/reference/simple-price
