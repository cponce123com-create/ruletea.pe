# Pantalla web en vivo

Android conserva el sorteo, la confirmación y el inventario. Esta pantalla es una proyección temporal de solo lectura: recibe el título, texto y color de cada casilla, ángulo, modalidad, premio fijo cuando corresponda, estado y resultado confirmado. Los nombres de participantes incluidos en las casillas son visibles a quien tenga el enlace. No se transmiten PIN, historial ni datos de entrega. La información pasa por el servicio configurado; el enlace es un secreto compartible y debe tratarse como privado.

## Cómo usar

1. Desplegar este repositorio como Web Service en Render utilizando `render.yaml`. Asegurarse de que la rama desplegada incluya este cambio. El servicio sirve tanto la página como la API bajo el mismo dominio HTTPS.
2. En Android guardar el evento, entrar al escenario, abrir **Controles del evento → Pantalla web en vivo** e usar la dirección prellenada o introducir la dirección `https://...onrender.com` de otro servicio.
3. Iniciar la sesión, copiar el enlace y abrirlo en la pantalla de proyección. Girar y gestionar los ganadores desde Android.
4. Para finalizar, abrir de nuevo los controles y pulsar **Finalizar sesión**. La app deja de publicar cuando pierde primer plano o el acceso administrativo.

El enlace contiene dos secretos de lectura en el fragmento y no se envía al servidor como parte de la URL. El servidor recibe la credencial de lectura por cabecera HTTPS. Cualquier persona con el enlace puede ver el evento durante su vigencia; no enviarlo a grupos públicos. El titular de la sesión mantiene una credencial independiente para actualizarla o cerrarla.

## Alcance y limitaciones

- Una única instancia del servidor mantiene las sesiones en memoria durante un máximo de 10 minutos sin publicaciones del teléfono. Reinicios o despliegues pueden eliminarlas: la app avisa cuando la sesión ya no existe y permite iniciar otra. La suspensión y los límites del servicio pueden interrumpir la conexión. No hay persistencia de sesiones ni garantía de entrega; la autoridad y el almacenamiento siguen en Android.
- Tras una pérdida de red la página muestra la interrupción y vuelve a intentar. Se envía una instantánea aproximadamente cada medio segundo mientras la app está en primer plano. Hay retardo variable; no se garantiza sincronía audiovisual exacta ni continuidad sin Internet.
- Se transmite el ángulo actual, por lo que la posición de la rueda puede revelar visualmente el resultado cerca del final. El texto de resultado solo se publica después de la confirmación local. No usar la pantalla como prueba criptográfica o auditoría del sorteo.
- El servicio aplica límites básicos de sesiones y tamaño, pero no sustituye una revisión de seguridad independiente ni protección completa contra abuso. La versión gratuita de Render puede suspenderse tras inactividad, presentar arranque lento y tiene límites de uso. Verificar el servicio y la conectividad antes de un evento.
- Las imágenes y el audio de Android no se transmiten. El enlace no permite girar desde el navegador, editar el evento ni guardar ganadores. Para pruebas sin Android permanece disponible la ruleta web independiente en la página principal.
- La app solo acepta servicios HTTPS con dominio `onrender.com`; no admite dominios personalizados en esta versión. La implementación de transferencia no permite redirecciones.

## Verificación

`node --test web/model.test.mjs web/live-client.test.mjs live/server.test.mjs`. Además ejecutar los controles Android del repositorio y probar en dos dispositivos reales: vinculación, varias modalidades y 50–60 casillas, confirmación/fallo de almacenamiento, bloqueo y retorno, rotación de pantalla, reconexión, vencimiento, reinicio del servidor y cierre de sesión. Los tests automatizados no sustituyen esa prueba integral.

En la pantalla en vivo, **Ver todas las casillas** despliega la lista de números y premios, útil para ruedas con muchos espacios.

## Conexión por código

La app muestra un código de seis dígitos cuando se inicia una sesión. Escribirlo en **Conectar con la app** en la web. El código es de un solo uso y dura dos minutos; si vence, cerrar la sesión en la app e iniciar otra. Después de conectarse, la página solo recibe permiso de lectura. El enlace largo sigue disponible como alternativa.

Un código corto puede ser adivinado: compartirlo únicamente de forma privada. El servicio limita globalmente los intentos a 20 por dos minutos en cada instancia para reducir el riesgo, pero esto no es protección absoluta y puede afectar a otros usuarios durante el bloqueo. La sesión puede perderse si el servicio se reinicia. No usar para información sensible; la pantalla muestra los nombres escritos en la ruleta a quien consiga acceso.

La opción **Ruleta sencilla** se prepara en la página, acepta de 2 a 60 opciones y gira durante veinticinco segundos (o sin animación si el navegador solicita reducir movimiento). Su resultado no se guarda ni sincroniza con Android y no controla inventario. El archivo JSON sigue disponible para quien lo necesite.

En la ruleta independiente, **Mezclar casillas** cambia su orden sin añadir ni quitar opciones. Cada casilla sigue teniendo la misma probabilidad; las etiquetas repetidas suman probabilidades. El acercamiento durante el frenado es visual y respeta la opción de reducir movimiento.

La versión actualizada de Android también comunica la fase visual para acercar la pantalla web durante el frenado. La duración del evento conectado sigue la configuración de la app. Una app anterior sigue conectando, pero no activa ese acercamiento automático.

La rueda independiente puede detenerse en diferentes puntos de la casilla ganadora, incluidos puntos próximos a sus bordes. Esa posición se elige después del ganador y nunca cambia la casilla ganadora; la fuerza solo cambia las vueltas de la animación.

El extremo flexible se alinea con los topes de madera según el tamaño de la rueda y el acercamiento. Es una simulación visual en 2D; no es física 3D ni altera la casilla seleccionada.
