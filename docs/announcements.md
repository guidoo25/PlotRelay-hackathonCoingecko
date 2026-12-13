# Avisos informativos

Disponible en Android 0.1.4, build 5, con la API actualizada. El endpoint administrativo existente `POST /api/notifications/broadcast` realiza un envío real a todos los dispositivos registrados. Usa el encabezado privado `x-admin-token` del servidor.

Ejemplo de cuerpo para publicar un aviso

```json
{
  "title": "Seis tokens de un vistazo",
  "body": "Ya puedes seguir hasta seis tokens con Duck Desk. Añádelo a tu pantalla de inicio para ver los últimos movimientos sin abrir la app.",
  "data": { "type": "info" }
}
```

Usa texto plano de hasta 120 caracteres para el título y 500 para el cuerpo. El contenido se muestra en el idioma enviado. Evita datos privados, pues Android puede mostrar el mensaje en la pantalla de bloqueo.

El servicio genera una notificación si el usuario las permite. Al tocarla se abre el aviso dentro de PlotRelay. Android conserva localmente hasta 50 avisos recientes para su apertura. Tras abrir un aviso se elimina su contenido guardado. No hay botones que abran enlaces ni soliciten firmas.

Si incluyes `panelId`, prevalece la navegación al panel. Los mensajes sin `type: info` conservan el comportamiento anterior. La versión 0.1.3 puede mostrar el aviso en la bandeja, pero carece del modal.

Para probar sin enviar mensajes reales usa `node --test test/announcement.test.cjs` desde backend tras compilar y ejecuta `AnnouncementTest` en Android.
