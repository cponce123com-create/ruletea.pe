# Auditoría de preparación de release — v0.17.0

Alcance: revisión incremental de código y registros de CI de la base v0.16.0, y cambios propuestos en v0.17.0. No es auditoría externa, pentest ni certificación. Las puntuaciones son estimaciones de madurez, no resultados medidos, y no sustituyen controles obligatorios.

## Evidencia comprobada en main v0.16.0 (8af4fc03a1424da0ff9ea7e50cb712358ead4b3f)
- Android CI: https://github.com/cponce123com-create/ruletea.pe/actions/runs/48667820569 (44/44 JVM, 98,4 % líneas y 73,0 % ramas core; SBOM 234 total / 85 runtime; build, SAST y OSV aprobados; 0 coincidencias de 234 coordenadas).
- Instrumentación PR #27: https://github.com/cponce123com-create/ruletea.pe/actions/runs/48667664598 (43/43 en API 35).
- No extrapolar estos datos a cobertura de UI, rendimiento, vulnerabilidades desconocidas o resultado del PR v0.17.

| Área | Madurez estimada de base | Evidencia / pendiente |
|---|---:|---|
| Motor JVM | 9.5/10 | Selección local uniforme, casos límite y estrés; no certificación estadística independiente |
| Registro de rondas | 9/10 | Escritura durable, recuperación, límite y no duplicidad; registro local no inviolable |
| Arquitectura | 8.8/10 | Dominio JVM y repositorio; app concentrada en AdminScreen/ViewModel, JSON acotado |
| Seguridad local | 9/10 | Keystore PIN/operaciones, permisos mínimos; pérdida de clave, reloj local, sin pentest |
| Gestión de eventos | 8.5/10 | Inventario, entregas, alias, cierre; defecto de configuración mutable tras cierre abordado en v0.17 |
| Interfaz y accesibilidad | 8/10 | Studio Pro y pruebas Compose; faltan inspección física, TalkBack y escalas de fuente |
| Geometría y render | 8.5/10 | Canvas, pruebas de proyección/ángulos, caché; no medición de FPS en hardware |
| Audio y escenario | 8/10 | Foco de audio y TTS opcional; falta sincronía y pantallas físicas |
| Persistencia y respaldo | 8/10 | Migración cifrada y borradores; respaldo parcial, falta recuperación integral |
| Testing y DevSecOps | 9/10 | JaCoCo, SAST, OSV, SBOM, firma debug; nuevo gate de release pendiente |
| Distribución | 6.5/10 | Debug verificado; candidato y firma manual implementados en v0.17, falta clave del propietario y ejecución |
| Control remoto | 4/10 | Núcleo de autorización probado, sin transporte ni segundo teléfono |

## Hallazgos atendidos en v0.17 (validación pendiente)
- Cierre de evento: el repositorio ya impedía nuevas rondas y operaciones, pero permitía guardar una nueva configuración del mismo evento. Se bloquean modificaciones y borradores de eventos cerrados, también en importación de imagen; se mantiene la consulta, exportación, selección y duplicación como nuevo evento. Se amplía test de repositorio.
- Mutaciones con biblioteca obsoleta: importación de fotos, restauración y limpieza ahora verifican que el snapshot siga siendo el guardado; el ViewModel impide más operaciones concurrentes con gestión. El cierre refresca historial si recuperó ronda pendiente.
- Distribución: CI antes generaba únicamente debug. Ahora compila y aplica lint de release, valida identidad/no-debuggable/checksum del candidato, y prueba arranque release en emulador con firma efímera. El workflow de firma exige checks de main exacto y huella esperada, con secretos separados.
- Documentación: badge de umbrales, evidencia actual y límites actualizados.

## Gates que siguen abiertos
P0 antes de APK definitivo: CI del PR y de main aprobado, firma del dueño configurada, validar huella/instalación/actualización con versión anterior. No se crea una clave definitiva sin el dueño.
P1 antes de uso en eventos: QA física con PIN y ciclo de vida, 2/24/60 casillas, 10/45/90 segundos, modos de reducción de movimiento, importación de fotos, cierre y reportes, errores de almacenamiento, TalkBack, fuentes ampliadas, orientación, audio/foco y pantalla externa. Medir FPS y memoria en hardware siguiendo PERFORMANCE-QA.md. Verificar restauración de datos: el respaldo integral no está implementado; no borrar instalaciones con datos.
P2 posteriores: implementar transporte remoto autenticado con pruebas en dos teléfonos, respaldo cifrado integral, evaluar Room y GPU solo con evidencia. La app se mantiene offline y gratuita; no se añaden pagos, apuestas ni red.

## Criterio de salida
No declarar 100 % completado ni nota 9.5 global hasta cerrar gates aplicables. El PR v0.17 no equivale a una publicación lista. Ver RELEASE.md y UI-QA.md. Revisión de todos los archivos/módulos sin ejecución física no demuestra ausencia de fallos.

## Seguimiento v0.18–v0.19
PR #29 fusionado, CI PR aprobado: 47/47 JVM, 48/48 Android, 98,7 % líneas y 73,4 % ramas de core, 234 Maven sin coincidencias OSV, smoke release aprobado. Respaldo portable cifrado por evento implementado y probado en emulador; falta transferencia física y prueba de tamaño máximo. v0.19 incorpora transporte y mando local autenticado, CI nuevo y QA de dos teléfonos pendientes. No actualizar notas globales hasta medir y auditar. Firma de propietario, calidad cinematográfica, UI, rendimiento y QA física siguen abiertos. El control remoto solo requiere LAN, no cloud.

## Seguimiento posterior a fase 3 — v0.24.0 candidato
Base PR #43 integrado en main 5569f6c698b6b87feea061d25e83e9f67723173a. PR: Android CI 48795113365 (72 tests JVM, 98,6 % líneas y 73,8 % ramas, 234 coordenadas Maven sin coincidencias OSV y SAST aprobado), instrumentación API 36 48795113384 (71 tests). El candidato release sin firma se genera; estos resultados no certifican la revisión v0.24.0. El presente lote optimiza búsquedas de ganadores/entregas (incluido número estable), conserva la lista de inscripción mientras espera confirmación del registro cifrado y añade pruebas. No se persiste el borrador de nombres en texto claro ni se cambia el esquema; si se abandona la pantalla o se bloquea la sesión, se descarta el borrador aún no confirmado. Revisar docs/PHASE-2-QA.md y PHASE-3-QA.md en teléfono físico. No se verificó acceso a entorno de firma, ni hay ejecuciones de Signed Android Release ni releases publicados observados al revisar. No crear clave nueva ni bajar los gates. v1.0.0: confirmar CI del candidato y de main, firma existente del propietario y su huella, actualización conservando datos, QA física y aprobación de publicación. El rendimiento, TalkBack, salida externa y mando en dos equipos no están certificados por CI.

## Base 0.24.0 validada; transición a candidato 1.0.0
PR #44 fusionado en 99ddc73d566a2b799465f78576866f9d5bbee726; Android CI de main 48799170865 e instrumentación 48799170893 aprobadas. 74/74 JVM, 72/72 Android 16, 98,6 % líneas y 74,6 % ramas del motor; 234 dependencias Maven sin coincidencias OSV; SAST 5 reglas sobre 79 archivos, cero hallazgos. Artefactos debug 16529636262 y candidato sin firma 16529397692 disponibles al revisar. No se observaron ejecuciones de firma ni releases publicados. El conector no permite consultar los secretos del entorno ni despachar ese workflow. No confundir datos de esta base con la futura ejecución de 1.0.0. Candidato 1.0.0 limita cambios a identidad, documentación y pruebas de scripts de distribución. La publicación y el resultado de las pruebas físicas permanecen pendientes; no hay un APK de producción verificado todavía. Ver V1-RELEASE-QA.md.
