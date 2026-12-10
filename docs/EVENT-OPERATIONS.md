# v0.15 — organización gratuita de eventos (51–60)

## Funcionalidades
- Administrador > Inicio > Gestionar evento y obsequios. Catálogo por etiqueta exacta de la ruleta (una ficha por etiqueta), hasta 60 fichas, 1–10000 unidades totales por ficha. Fotos locales mediante selector Android, con el límite y la miniatura existentes.
- Hasta 500 participantes con alias y código aleatorio por evento; sin cobros, datos de contacto, DNI ni autenticación de participantes. No es un registro de inscripciones en red ni un mecanismo para elegir ganadores.
- Entregas manuales de obsequios físicamente entregados: exige ronda REVEALED del mismo evento, etiqueta idéntica, participante existente y disponibilidad; una entrega por ronda, hasta 500 entregas persistidas. Las rondas RECOVERED/PENDING, ajenas, sin ID y fuera del historial retenido no pueden usarse. No se consume stock al girar ni se altera el resultado o la probabilidad; el catálogo informa disponibilidades.
- Reporte CSV (evento, cantidades, códigos y entregas, sin alias, imágenes o PIN). Los códigos siguen siendo datos locales vinculables; tratar el archivo como privado. Usa protección de fórmulas de Csv. Cierre irreversible en esta versión: congela operaciones y bloquea nuevas rondas; consultar/exportar sigue disponible.
- Organizador, patrocinador, mensaje de bienvenida y logotipo público por evento, compartidos con la salida externa. Solo se muestran estos campos públicos: no se proyectan alias ni lista de entregas. TTS conserva frases fijas.
- Conserva JSON de configuración sin datos de participantes, stock, entregas ni branding. Duplicar/importar crea un evento independiente sin registros de gestión. No borrar un evento con registros para evitar perder entregas. Las referencias de foto/logotipo también quedan protegidas durante limpieza.
- No hay pagos, apuestas, comercio, red ni permisos adicionales.

## Arquitectura y límites
EventOperations y EventCommand son dominio JVM puro. El adaptador EventOperationsStore usa JSON versionado por evento en las preferencias locales existentes; las escrituras son durables y se bloquean tras fallo de commit en el proceso. El repositorio comprueba evento activo y consulta el historial real, el ViewModel serializa operaciones y controla acceso al escenario. Límite de 512 Ki caracteres por registro de evento. El cierre requiere recuperación correcta del registro. Este almacenamiento local no es un registro inviolable ni una copia de seguridad de operaciones; la pérdida del dispositivo puede perder los datos. El límite de historial global de 100 rondas sigue vigente: registrar entregas oportunamente.

## Pantalla externa
La salida sigue siendo Android Presentation de solo lectura. Si se invalida la pantalla durante una actualización, se descarta la presentación obsoleta y se informa desconexión; los callbacks de DisplayManager permiten recuperar la vista con la última instantánea. Probar conexión/desconexión física. No existe control remoto de red en esta versión.

## Diseño de control remoto local (59–60, no implementado)
No abrir un puerto ni añadir INTERNET hasta elegir un transporte autenticado. Propuesta: sesión temporal aprobada desde el administrador, emparejamiento presencial con código de un solo uso y confirmación de identidad, TLS con clave/certificado fijado al emparejar, credenciales de sesión efímeras, expiración, revocación, límite de conexiones/intentos y números de secuencia para evitar repetición. Un único host ejecuta la rueda y valida comandos. Permitir únicamente inicio cuando está listo, pausa de nuevos inicios entre rondas y silenciamiento; ningún comando puede seleccionar resultados, modificar inventario, editar eventos, consultar PIN/alias ni interrumpir una ronda iniciada. Cerrar sesión al bloquear, salir, cerrar evento o perder la conexión; no repetir comandos pendientes al reconectar. Probar autorización, caducidad, replay, desconexión, carrera de inicio y aislamiento de la pantalla pública antes de habilitar red. Pendiente implementación y evaluación de seguridad; no afirmar emparejamiento funcional.

## QA
- EventOperationsTest: stock, unicidad, ronda válida, cierre, reporte y referencias.
- EventOperationsStoreTest: persistencia, corrupción y aislamiento del respaldo.
- EventOperationsUiTest: cierre y exportación. Pruebas físicas adicionales de fotos, salida externa y navegación con fuente grande pendientes.
- `./gradlew :core:engine:test :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest`; OSV y Semgrep obligatorios.

## Protección v0.16
Los registros de gestión se migran al iniciar la biblioteca a sobres AES-256-GCM con clave separada en Android Keystore y AAD ligada al ID del evento. Cada migración se confirma y retira la entrada JSON anterior en una sola escritura; no hay retorno a texto claro ante un error de autenticación. Si se pierde la clave o hay un registro dañado, se informa error de almacenamiento y no se crean claves de reemplazo sobre sobres existentes. La migración es por evento, no globalmente atómica. La retirada de preferencias no garantiza borrado forense de copias antiguas. El historial de rondas, configuraciones y archivos de imágenes no forman parte de este cifrado. CSV exportado sigue siendo un documento sin cifrado propio. No hay respaldo integral de gestión todavía.

## Actualización v0.19
El diseño de transporte local anterior se implementa como mando TLS opt-in, sin exponer registros de gestión ni alterar probabilidades. Consultar REMOTE-CONTROL.md para estado y límites de validación. Los párrafos de red de v0.15 describen esa versión histórica.
