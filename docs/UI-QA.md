# Ruletea.pe v0.8.0 — verificación visual y funcional
Rediseño del administrador a partir de capturas reales de v0.7.0. Se mantiene el escenario, motor, almacén local, PIN y registro de rondas.

## Lista de comprobación en dispositivo (pendiente de ejecutar)
- Iniciar con PIN existente y crear PIN en una instalación limpia.
- Verificar márgenes de estado, notch, teclado y navegación con gestos.
- Revisar las cuatro pestañas en anchos de 320, 360, 411 y 600 dp; fuente normal y ampliada.
- Confirmar que Guardar y Abrir escenario son accesibles sin desplazarse hasta el final.
- Cambiar duración/tema, navegar entre pestañas y volver: los cambios deben mantenerse hasta guardar o descartar.
- Nuevo, duplicar, cambiar y eliminar evento; advertencia con cambios sin guardar.
- Buscar por texto/número, añadir, editar, recolorear, reordenar y borrar una casilla; límites 2–60.
- Importar y quitar foto, regresar del selector protegido por PIN y revisar el mismo editor.
- Ajustes de cámara, materiales, calidad, audio, efectos, estilo de resultado, movimiento reducido y pantalla externa.
- Exportar CSV, filtrar historial, mostrar estado recuperado.
- Abrir escenario, completar ronda y regresar al administrador; no debe aparecer un control administrativo en la pantalla externa.
- Revisar rendimiento del editor de 60 casillas y dispositivo horizontal.
- Confirmar que la actualización conserva eventos, imágenes, historial y PIN anteriores.

## Decisiones
Interfaz administrativa de fondo oscuro independiente de la temática del escenario, navegación inferior de cuatro destinos, listado diferido de casillas/resultados, edición contextual, ajustes agrupados y acciones persistentes. El estilo del escenario público conserva su configuración.

## Regresión v0.9.0
- Actualizar desde v0.8 con PIN configurado y verificar el mismo PIN. No borrar datos para hacer la prueba.
- Bloqueo tras cinco intentos y cierre/reapertura; cambio de PIN y verificación tras reinicio.
- Comprobar que la pantalla de carga inicial no congela el dispositivo y que no aparece un PIN nuevo si faltan las credenciales cifradas.
- Ejecutar tests instrumentados de Keystore, navegación, buscador, migración y corrupción; revisar informes de Actions.

## Studio Pro v0.12
- Verificar icono adaptativo y splash de sistema sin pantalla blanca, PIN previo y estados de carga.
- Crear evento desde cada plantilla, revisar la vista previa y cancelar sin modificar la biblioteca. Probar límites de 2/60 casillas, 10/90 segundos y 20 eventos.
- Comprobar que los contadores corresponden a las rondas retenidas y distinguen confirmadas/recuperadas; sin datos ficticios.
- Verificar TalkBack en pestañas, títulos, colores e interruptores; tamaños de fuente 1.0, 1.5 y 2.0; dock accesible y etiquetas sin recorte.
- Ejecutar `./gradlew :app:connectedDebugAndroidTest`. Inspección visual en equipos físicos pendiente. Consultar [sistema de diseño](DESIGN-SYSTEM.md).

## Compatibilidad v0.12.1
- API 26 y 27: arranque con tema oscuro, navegación visible/legible, PIN y regreso del escenario; API 31+ mantiene splash nativo. Verificar en dispositivos o emuladores de esas versiones; CI habitual usa API 35.
- Lint sin errores NewApi, sin elevar minSdk ni suprimir el chequeo.

## Escenario v0.14
- Probar relación de aspecto 16:9, 4:3 y ventanas estrechas, texto ampliado y notch. Comprobar acciones y panel desplazable, temas, reducción de movimiento, lectura del resultado y conexión/desconexión externa.
- Música y narración apagadas de forma predeterminada. Probar cada volumen, voz local instalada y ausente, bloqueo de pantalla y pérdida/recuperación de foco de audio. No debe haber audio fuera de una ronda en primer plano ni resultados no confirmados.
- Ver [STAGE-AV.md](STAGE-AV.md) y PERFORMANCE-QA.md para pruebas físicas pendientes.

## Cierre de evento y actualización v0.17
- Cerrar un evento gratuito con entregas; comprobar Inicio, Ruleta y Ajustes en modo consulta, que no permite guardar ni abrir escenario, pero permite exportar y duplicar como evento nuevo. El duplicado no hereda operaciones. Cambiar de evento y regresar mantiene los registros cerrados.
- Probar upgrade con certificado compatible y datos de prueba; no borrar datos de usuarios para forzar instalación. Probar lanzamiento release y volver al administrador, pantalla externa, fuente ampliada, TalkBack y ciclo de vida. La prueba smoke API 35 no sustituye estas comprobaciones físicas.

## Respaldo portable v0.18
- En Inicio, exportar un evento abierto/cerrado, verificar validación de contraseña, cancelación del selector y nuevo PIN de acceso. Restaurar en instalación nueva y en biblioteca con otro evento distinto; comparar cantidades, fotos, estados, IDs, entregas e historial. Repetir con contraseña incorrecta, archivo truncado y evento duplicado. Comprobar que no se sobrescriben eventos ni se eliminan rondas para liberar espacio. Probar archivo máximo en un dispositivo de memoria limitada. No desinstalar el origen sin validar la copia.

## Mando remoto v0.19
Seguir REMOTE-CONTROL.md en dos teléfonos de la misma red privada. Comprobar que no hay listener antes de generar invitación, que huella/prueba incorrectas y rechazo no permiten iniciar, que la sesión no sobrevive al bloqueo/desconexión y que no se cancela ni modifica una ronda iniciada. Probar estados, latencia, fuentes, pantalla externa y audio. No mostrar el código a espectadores. Emulador loopback no sustituye QA LAN.
