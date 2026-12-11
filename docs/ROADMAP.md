# Ruletea.pe
## v0.20.0 — registro y manager de ganadores (en validación)
- Archivo cifrado por evento de hasta 500 resultados, con registro antes del movimiento y actualización atómica al confirmar o recuperar la ronda.
- Selección opcional de participante antes del giro y asignación posterior desde escenario o gestor. Búsqueda, filtros, reporte por códigos y respaldo cifrado. Entrega física independiente.
- Pendiente CI, pruebas físicas, reglas de stock/repetición, correcciones auditables y exportación nominal/PDF. Siguiente: v0.21.0 participantes, números y mixta; v0.22.0 interfaz; v0.23.0 espectáculo; v0.24.0 optimización/auditoría; v1.0.0 APK firmado.

## v0.19.1 — producto orientado a eventos
- Cambiar lenguaje del escenario, mando y asistente; fichas numeradas y premio legible. [Producto y eventos](PRODUCT-EVENTS.md).
- Priorizar ganador antes/después del giro, manager y resumen; después participantes y modo mixto gratuitos. Mantener trabajo de escenario, UI, optimización, auditoría y firma. Propuestas todavía no implementadas; CI del parche pendiente.

## v0.19.0 — mando remoto local
- Invitación privada, TLS con certificado efímero y huella, aprobación presencial, pausa/silencio/inicio/estado y cierre de sesión. [Control remoto](REMOTE-CONTROL.md).
- CI nuevo y pruebas físicas entre dispositivos pendientes. Siguiente lote v0.20: espectáculo cinematográfico; después interfaz, optimización, auditoría y firma.

## v0.18.0 — respaldo portable cifrado
- Archivo .rtb por evento con configuración, operaciones, historial retenido y miniaturas. Importación sin sobrescribir; reemplaza solo demo intacta. [Respaldo cifrado](ENCRYPTED-BACKUP.md).
- PR #29 fusionado y validado (47 JVM, 48 Android; 98,7 % líneas y 73,4 % ramas, 234 coordenadas/0 coincidencias OSV); CI main todavía en validación al iniciar v0.19.

## v0.17.0 — preparación de distribución
- Cierre de eventos de solo lectura y rechazo de mutaciones con estado obsoleto.
- CI release sin firma, verificación de identidad y huella, prueba de arranque en emulador y firma manual protegida. [Distribución](RELEASE.md) · [Auditoría](RELEASE-AUDIT.md).
- PR #28 fusionado: CI y 43 instrumentadas en main aprobados; arranque release con firma efímera aprobado. Firma del propietario, QA física y control remoto real pendientes.

## v0.16.0 — seguridad y calidad
- Cifrado autenticado de operaciones y migración de registros previos; núcleo de autorización remota sin transporte.
- Pruebas de estrés deterministas, umbrales de cobertura y SBOM de Maven resuelto. [Quality gates](QUALITY-GATES.md).
- PR #27 fusionado y CI de main aprobado: 44 tests JVM, 43 instrumentados en PR, 98,4 % líneas/73,0 % ramas, 234 coordenadas/0 coincidencias OSV. Quedan integración remota real, QA física, respaldo integral y distribución firmada.

## v0.15.0 — gestión de eventos gratuitos
- Catálogo local con fotos, participantes por alias, stock y entregas vinculadas a rondas confirmadas; cierre y reporte CSV.
- Identidad pública, logotipo y bienvenida; mejor manejo de desconexión de Presentation. Diseño de control remoto autenticado, transporte pendiente. [Gestión de eventos](EVENT-OPERATIONS.md).
- Validación CI y pruebas físicas pendientes.

## v0.14.0 — escenario audiovisual
- Corrige el error de tipo ARGB de v0.13.0 en WheelRenderer.kt, línea 126.
- Composición adaptable y panel de resultado, tres fondos con cinco temáticas, salida externa read-only, música original, TTS español local y tres volúmenes. [Escenario y audio](STAGE-AV.md).
- Pruebas adicionales de geometría, WAV, persistencia, fondos y panel. CI y QA física pendientes. Siguiente lote 51–60: gestión de eventos y obsequios gratuitos, personalización y control local.

## v0.13.0 — editor avanzado y motor gráfico
- Edición múltiple, ordenación por arrastre visible y destino numérico, HEX/RGB, separación de etiquetas, paleta y zoom/rotación de vista previa.
- Materiales, canto, puntero y sombra refinados con Canvas. OpenGL ES diferido hasta mediciones físicas. [Editor y gráficos](EDITOR-GRAPHICS.md).
- Pruebas JVM y Android nuevas; pendiente validar CI y QA física. Siguiente lote 41–50: composición y multimedia del escenario.

## v0.12.1 — compatibilidad del tema con Android 8.0
- Elimina el atributo de tema `windowLightNavigationBar` (API 27) del recurso base API 26; la apariencia oscura se conserva por defecto y mediante WindowCompat. Sin cambios en minSdk ni supresiones de Lint.
- Base v0.12.0: 29 pruebas instrumentadas aprobadas; CI falló por NewApi. Validación del parche pendiente.

## v0.12.0 — Studio Pro
- Identidad, tokens, componentes, icono adaptativo y splash; dashboard con métricas reales y asistente de tres pasos con seis plantillas reutilizables.
- Semántica, contraste y acciones adaptadas a pantallas estrechas; cinco pruebas instrumentadas adicionales. [Diseño](DESIGN-SYSTEM.md).
- Validación CI y QA física pendientes. Las tareas 31–40 (editor múltiple, arrastre, zoom, geometría) pertenecen al siguiente lote.

## v0.11.0 — persistencia y rendimiento
- Borradores locales, respaldo JSON de configuraciones sin fotos ni credenciales, restauración aditiva.
- Texturas, miniaturas y audio asíncronos, caché LRU, registro confirmado antes de revelar y pruebas adicionales.
- [Protocolo de rendimiento](PERFORMANCE-QA.md); CI y mediciones físicas pendientes.

## v0.10.1 — estabilización de CI y dependencias
- Baseline v0.10.0: 10 coincidencias OSV, todas build-tool; 18 pruebas Android aprobadas.
- Constraints para versiones corregidas, CI por ref y agrupación de actualizaciones automáticas. Pendiente confirmar CI completo.

## v0.10.0 — remediación (en validación)
- [Plan de remediación](REMEDIATION.md): inventario OSV con orígenes, actualización coordinada de herramientas y arquitectura StudioRepository/StudioViewModel.
- Guardado explícito y lanzamiento confirmados fuera del hilo principal; no presentar un resultado confirmado si el registro falla.
- Pendiente nueva resolución de dependencias, CI y pruebas de emulador.

## v0.9.0 — seguridad y calidad
- Migración compatible del PIN a AES-GCM/Android Keystore y bloqueo ante corrupción.
- Límites de dominio y puerto de repositorio, preparación independiente de rondas.
- Gradle Wrapper verificado, JaCoCo, SAST, OSV, validación de manifiesto y workflow instrumentado.
- [Arquitectura y decisiones](ARCHITECTURE.md) y [política de seguridad](../SECURITY.md).
- Pendiente confirmar primera ejecución de los nuevos controles y QA física.

## v0.8.0 — Studio UI
- Administrador rediseñado con Inicio, Ruleta, Ajustes e Historial; acciones persistentes, buscador y editor contextual, navegación, tarjetas uniformes, PIN renovado e icono de aplicación.
- Paleta administrativa independiente del tema del escenario; mantiene todas las funciones anteriores.
- [Lista de verificación visual y funcional](UI-QA.md), pendiente de ejecución en dispositivo.

## v0.7.0 — fiabilidad local
- Registra el resultado de cada demostración antes del inicio visual, con identificador de ronda y una única ronda pendiente.
- Finalización idempotente; si el proceso se interrumpe, el registro pendiente se recupera sin una nueva selección y se marca RECOVERED. El CSV incluye ID y estado.
- Limpieza manual de miniaturas no utilizadas, con confirmación y referencias de todos los eventos.
- Pruebas JVM de recuperación y pruebas Android de migración y persistencia; CI compila el APK instrumentado.
- Conserva geometría en perspectiva, cámaras, acabados, perfiles gráficos, pantalla externa, PIN, imágenes, temas y sonido.
## Pendientes
- Ejecutar connectedDebugAndroidTest en emulador o teléfono; medir FPS y verificar pantallas externas.
- Pruebas de accesibilidad y ciclo de vida, optimización del almacenamiento y auditoría integral.
- El inventario gratuito ya existe. Quedan transporte remoto autenticado, respaldo integral y APK firmado con clave del propietario.
No hay pagos ni apuestas. El registro local no es inviolable y no reemplaza auditoría independiente. El modo RECOVERED informa que la presentación pudo interrumpirse; no confirma que el público haya visto el resultado. No hay Chromecast nativo ni motor OpenGL.

## v0.24.0 — optimización y auditoría (CI validada)
Fases 1–3 integradas en main. Optimización del gestor, confirmación de inscripción masiva y documentación de los gates de distribución. No se modifica motor de selección, cifrado ni permisos. Cierre sujeto a CI, pruebas físicas y firma del propietario. v1.0.0 requiere nueva revisión exacta de main y APK firmado, no se publica con clave debug.

## v1.0.0 — candidato de distribución
Versión y código actualizados, pruebas adicionales del empaquetado y registro de aceptación por APK. Sin cambios en el motor ni en datos/seguridad respecto a la base 0.24.0 validada. Pendientes CI de esta revisión, certificado del propietario, APK firmado y QA física. No declarar lanzamiento público hasta completar la aceptación.

## Remediación v1.1.0
Seis lotes ordenados, un PR por versión: v1.0.1 inventario y fotos; v1.0.2 integridad/concurrencia; v1.0.3 administración/archivado; v1.0.4 UX/geometría; v1.0.5 rendimiento; v1.1.0 aceptación y distribución. [Plan y gates](V1.1-REMEDIATION.md). No pasar al siguiente si CI falla; conservar QA física y firma del propietario como puertas de salida.
