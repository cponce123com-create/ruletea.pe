# Ruletea web: primera etapa

Sitio estático para abrir configuraciones JSON exportadas desde Ruletea Android y girar en el navegador. En Android, guardar los cambios y usar **Más → Exportar configuración**; transferir el JSON al equipo y seleccionarlo en la página. Si contiene varios eventos, elegir uno de la lista. El archivo se lee localmente, sin enviarlo a un servidor.

**Limitación esencial:** los giros web son independientes y no se reflejan en Android; no consultan inventario ni guardan ganadores. No usar la página para adjudicar premios con stock controlado ni asumir que el resultado aparecerá en la app. La exportación de configuración incluye todos los eventos configurados, sin imágenes, historial ni PIN. El cierre o la recarga de la página descarta la configuración y el resultado cargados. No se implementa enlace en vivo, QR, publicación de sesión ni sincronización.

## Render

El repositorio incluye `render.yaml` para un Static Site que publica `web`. También puede configurarse manualmente: raíz del repositorio, build `true`, directorio `web`. Crear un Blueprint desde el repositorio y seleccionar la rama fusionada. El sitio no necesita base de datos. El uso de Render puede estar sujeto a límites de ancho de banda y compilación; revisar el panel antes de publicar. Las cabeceras de `render.yaml` requieren un despliegue mediante Blueprint; si se configura manualmente, replicarlas en el panel.

## Comprobación

`node --test web/model.test.mjs`. Para probar la interfaz localmente servir el directorio `web` mediante un servidor HTTP y abrirlo en un navegador. Para la siguiente etapa se necesita un servicio con almacenamiento persistente, autorización de sesión y protocolo sincronizado; solo Android debe seleccionar y confirmar el resultado en los eventos gestionados por la app.

La opción de **pantalla en vivo** usa un Web Service diferente de la página estática independiente. Al desplegar el `render.yaml` actual, el servicio sirve ambos modos y la API en el mismo dominio. Consultar [la guía de pantalla en vivo](../live/README.md).

### Pantalla pública para eventos

En Participantes, abre «Abrir pantalla pública» y mueve esa ventana al monitor o televisor extendido. Comparte solo esa ventana. Mantén visible el panel de control para que el navegador siga animando el giro. Activa el sonido en una sola ventana para evitar ecos.

La segunda ventana recibe por BroadcastChannel el ángulo, el zoom, la fase, el multiplicador revelado y la categoría ganadora. No recibe nombres ni saldos. Esta separación visual no restringe el acceso al navegador del organizador. No compartas el perfil del navegador ni el escritorio entero. No hay transmisión a otro dispositivo. Al recargar el panel se genera un canal nuevo y hay que volver a abrir la proyección. La pantalla pública se puede recargar dentro de la misma sesión.

### Historial individual de fichas

Selecciona una persona y despliega «Movimientos de fichas». Cada movimiento muestra el saldo anterior y posterior. El CSV usa separador de punto y coma, fechas UTC y el identificador de la persona. El panel presenta fechas en la zona horaria del dispositivo. Los premios físicos siguen en el detalle de la ronda.

La actualización de IndexedDB conserva los saldos existentes como «Saldo anterior». La apertura, las recargas, los registros, las devoluciones y los premios en fichas se guardan junto al cambio de saldo en una sola transacción. Los respaldos v4 incluyen los movimientos y admiten restauración en un perfil vacío. Los v3 conservan su saldo sin reconstruir operaciones anteriores. Guarda el JSON en privado, contiene nombres. El CSV sirve para consulta y no reemplaza el respaldo.

Antes de actualizar, termina la ronda y descarga el respaldo. Cierra las pestañas antiguas de participantes y vuelve a abrir el panel para que usen la misma versión de la base. Los datos son locales, modificables desde el navegador y sin validación externa.
