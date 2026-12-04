# Beneficios por tenencia de tokens

Campañas Solana para comercios con un beneficio textual, un mint exacto, una cantidad mínima y una ventana temporal. Ejemplo de campaña temática: Semana Jensen Huang, crema gratis al comprar café para quien tenga al menos 0,1 NVDAx.

Construir con `npm run build` y aplicar la migración con `npm run migrate` desde backend. `SOLANA_RPC_URL` configura el RPC. El valor predeterminado es mainnet-beta. Usar el mint y el RPC de la misma red.

## API

- `POST /api/perks` requiere sesión Bearer del creador.
- `GET /api/perks?offset=0` devuelve hasta 50 campañas abiertas que aún no terminaron. Puede incluir campañas futuras, con `active: false`.
- `GET /api/perks/:id` devuelve la campaña y su estado actual.
- `GET /api/perks/:id/eligibility` requiere sesión Bearer y verifica la wallet autenticada.
- `PUT /api/perks/:id/close` requiere sesión del creador y cierra la campaña de forma idempotente.

Ejemplo de cuerpo de creación. Sustituir `MINT_VERIFICADO_DE_NVDAX` por la dirección real publicada por el emisor y elegir fechas futuras antes de enviarlo.

```json
{
  "merchantName": "Café Central",
  "title": "Semana Jensen Huang",
  "benefit": "Crema gratis al comprar un café",
  "tokenMint": "MINT_VERIFICADO_DE_NVDAX",
  "tokenSymbol": "NVDAx",
  "minimumBalance": "0.1",
  "startsAt": "2026-12-07T00:00:00-05:00",
  "endsAt": "2026-12-14T00:00:00-05:00"
}
```

El símbolo es una etiqueta del creador. La elegibilidad depende exclusivamente del mint. `minimumBalance` es una cadena decimal positiva para conservar precisión. El servicio suma las cuentas del mismo mint de la wallet con confirmación finalized y soporta cuentas SPL Token y Token-2022. Devuelve saldo en unidades atómicas, decimales, slot y fecha de consulta. Si no hay cuentas, devuelve saldo cero, decimales null y elegibilidad falsa. Un error del RPC produce HTTP 502.

La respuesta es informativa y representa el momento de consulta. Las campañas son creadas por perfiles autenticados, y el nombre comercial es declarado por su creador. La verificación de identidad comercial, los canjes, sus límites por cliente, los pagos y la acreditación de ahorro requieren implementación adicional. CoinGecko continúa disponible en el módulo de mercado, y la verificación de tenencia usa directamente Solana RPC.

## Verificación

`node --test test/perks.test.cjs` después de construir. Las pruebas HTTP crean y eliminan un esquema PostgreSQL aislado usando DATABASE_URL. Incluyen umbrales exactos, suma de cuentas RPC, errores del proveedor, autenticación, creación, listado, elegibilidad, cierre con control de propietario y reversión de la migración. Las respuestas RPC de las pruebas son simuladas.
