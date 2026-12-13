# Pase único de PlotRelay

El [registro de acceso](../backend/src/premium/catalog.json) viene desactivado, sin precio, destinatario ni diseños de pago. El usuario mantiene el acceso gratuito habitual y los exclusivos Seeker conservan su restricción de dispositivo.

## Interruptor del servidor

Mantén `CATALOG_PASS_ENABLED=false` durante la preparación. Aunque existan precio, destinatario y diseños configurados, la API devuelve únicamente `enabled=false` y una lista vacía. El editor no muestra candados de pago, precio ni diálogo. Se mantienen las restricciones propias de Seeker.

La variable tiene prioridad sobre `enabled` del JSON. Si se omite, se usa el JSON. Con la preparación completa, cambia la variable a `true` y reinicia todas las instancias de la API. Una configuración de cobro incompleta impide el arranque en modo activo. Al actualizar permisos, el editor muestra el candado y el precio solo en diseños seleccionados para quienes aún no tienen el pase. Tocar uno abre el diálogo de compra única. Para ocultarlo, vuelve a `false` y reinicia la API.

El backend incluye las dos variantes de R2 de la revisión actual y de la anterior declarada. Al retirar una revisión del registro, revisa también sus objetos históricos en R2.

## Qué compra la wallet

Una compra permanente en SOL da acceso a todos los identificadores de `premiumIds`, presentes y futuros. Una wallet autenticada que ya compró conserva su acceso ante cambios de precio, reinstalaciones y cambios de teléfono. La cuenta invitada, una dirección de cartera escrita en un gráfico y el saldo de tokens no conceden el pase.

Los diseños clásicos y dinámicos usan la misma lista. Para añadir un diseño de pago basta con agregar su ID, además de registrarlo como indica la [guía de Rive dinámicos](dynamic-rives.md). Si varios IDs apuntan al mismo archivo deben compartir el nivel de acceso. Por ejemplo, la demo dinámica y News Flash usan el mismo binario. La API rechaza configuraciones ambiguas.

## Preparación para producción

1. Compila el backend con `npm run build` y aplica las migraciones de TypeORM con `npm run migrate` en el entorno correspondiente. Conserva la tabla `catalog_pass` y sus copias de seguridad. Ahí se registra la compra por wallet.
2. Despliega primero la API con el pase desactivado. Comprueba `GET /api/catalog-pass` y `GET /api/catalog-pass/files/whale-lake-v1.riv`. Despliega después el [Worker de R2](../workers/rives-proxy/src/index.ts) con `CATALOG_API` apuntando a la API correcta. El Worker consulta el permiso en cada descarga de un archivo Rive. Si la API queda inaccesible, el Worker rechaza las nuevas descargas. Comprueba que el bucket no tenga otra ruta pública y purga respuestas antiguas antes de restringir un archivo.
3. Distribuye una compilación firmada con el pase. Las APK anteriores pueden seguir usando archivos que ya habían descargado y no muestran el flujo de compra. No es posible retirar copias ya distribuidas. Las cotizaciones públicas de mercado que comparten varios diseños siguen disponibles.
4. Antes de habilitar cobros, valida el flujo de firma y restauración con la wallet y el canal de distribución previstos. La prueba automática usa claves efímeras y un RPC simulado. Verifica las condiciones de venta de la tienda. La implementación exige Solana Mainnet y comprueba el mensaje exacto firmado. Si una wallet modifica instrucciones, la verificación automática del pago puede fallar. Investiga la firma antes de indicar al usuario que vuelva a pagar.
5. Configura en el backend un secreto aleatorio independiente `CATALOG_PASS_SECRET` de al menos 32 caracteres y un `SOLANA_RPC_URL` de Mainnet con historial. Nunca incluyas la clave privada de la wallet receptora. En el JSON configura `recipient` con la dirección pública receptora verificada, `priceLamports` como entero positivo, `premiumIds` con los IDs elegidos y conserva `enabled` en falso. Compila y despliega el backend. No hace falta modificar Android para cambiar el precio o el listado.
6. Para volver al catálogo gratuito configura `CATALOG_PASS_ENABLED=false` y reinicia la API. Conserva los registros de compra. Los cambios se reflejan cuando la app actualiza sus permisos y el launcher recibe otra captura.

## Comprobación y recuperación

- El editor muestra el precio único y el destino antes de abrir la wallet. La app revisa la cuenta conectada, el importe y la instrucción de transferencia. El usuario autoriza la operación en su wallet.
- La API usa una referencia por orden y reutiliza la misma cotización mientras siga vigente. Confirma por RPC la transacción finalizada, su resultado, la firma del comprador y el mensaje completo. La comprobación de una compra ya registrada usa PostgreSQL.
- Si la app se cerró durante la compra, abre un diseño bloqueado con la misma wallet y pulsa **Verificar compra**. Esta acción no firma ni envía fondos.
- El permiso de descarga dura 15 minutos. El cliente lo renueva en primer plano, al abrir el catálogo y en la actualización del widget. El Worker solo recibe el permiso temporal. Cambiar de sesión invalida el acceso local.
- Desde `backend`, ejecuta `npm run build && node --test test/catalog-pass.test.cjs test/catalog-worker.test.cjs` con PostgreSQL de pruebas. En Android, `CatalogPassTest` comprueba cambios de sesión, compatibilidad Seeker y rechazo de transacciones alteradas sin pedir firmas.
