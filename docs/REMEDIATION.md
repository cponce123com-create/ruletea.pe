# Plan de remediación v0.10
Referencia: auditoría v0.9, 61 coincidencias OSV / 15 coordenadas / 60 avisos.
Origen: https://github.com/cponce123com-create/ruletea.pe/actions/runs/48648690409/job/149519243122

## Tareas 01–05
- La línea base original se conserva en security-baseline-v09.tsv. Su inventario era plano: no atribuir hallazgos al APK sin prueba.
- El nuevo inventario registra ámbito, proyecto, configuración e ingreso de cada dependencia. El informe JSON de hallazgos conserva todos los orígenes. Todos los hallazgos siguen bloqueando CI; no hay exclusiones.
- Actualización coordinada: AGP 9.2.1, Kotlin 2.4.21, Gradle 9.4.1, JDK 17 y build-tools 36.0.0; compile/target SDK 35 y min SDK 26 sin cambios. Migración a Kotlin integrado en AGP. Kotlin 2.4.21 supera la versión corregida de GHSA-r937-wjx7-w2jp.
- No se fuerzan versiones transitivas sin comprobar qué componentes quedan en el nuevo grafo. El siguiente informe indicará qué remediaciones específicas quedan pendientes.
- Mantener pruebas Keystore, migración, bloqueo, permisos mínimos, análisis estático y emulador.
- No declarar completada la seguridad hasta obtener un escaneo OSV y CI del nuevo commit.

## Fuentes oficiales
- https://developer.android.com/build/releases/agp-9-2-0-release-notes
- https://developer.android.com/build/migrate-to-built-in-kotlin
- https://kotlinlang.org/docs/gradle-configure-project.html
- https://github.com/advisories/GHSA-r937-wjx7-w2jp
- https://gradle.org/release-checksums/

## Verificar
`./gradlew :core:engine:test :app:lintDebug :app:assembleDebug`
`./gradlew -I ci/dependencies.init.gradle writeResolvedDependencies`
`python3 ci/scan_dependencies.py build/security/resolved-dependencies.tsv`
`./gradlew :app:connectedDebugAndroidTest`

## Tareas 06–10: arquitectura incremental
- StudioRepository: unifica acceso a archivos/preferencias, operaciones IO y mensajes técnicos constantes.
- StudioViewModel + StateFlow: biblioteca persistida, historial, navegación, guardado, importación, limpieza y exportación; una sola fuente de estado para el administrador.
- MainActivity: sesión de acceso, resultado de selectores y ventana. No mantiene la biblioteca en remember ni serializa JSON.
- Guardar/abrir escenario: confirmación durable en IO; error conserva borrador mientras la pantalla permanece abierta. No publicar un ganador como confirmado si falla el registro final.
- Prueba instrumentada de adaptador y recuperación. Los borradores ante proceso muerto y ViewModels por sección siguen pendientes; no se afirma finalizada la fase 2 hasta validar el nuevo CI.

- Regresión adicional: clave Keystore huérfana no permite reiniciar PIN; port StudioDataSource y prueba de lanzamiento únicamente tras guardado confirmado. Clasificación OSV enriquecida con severidad publicada (UNKNOWN si no se puede obtener), sin cambiar el gate.

## v0.10.1 — cierre de hallazgos y aislamiento de CI
Evidencia v0.10.0: main/PR #18 compiló y aprobó SAST, lint, manifiesto y 18 pruebas Android. OSV pasó de 61 a 10 coincidencias (233 coordenadas, todas las 10 de build-tool). Se conserva el nuevo baseline en security-baseline-v010.tsv.
- https://github.com/cponce123com-create/ruletea.pe/actions/runs/48652371072
- https://github.com/cponce123com-create/ruletea.pe/actions/runs/48652105484

### Parches dirigidos
| Módulo | Detectado | Versión objetivo |
| --- | --- | --- |
| guava | 33.3.1-jre | 33.7.2-jre |
| commons-lang3 | 3.16.0 | 3.18.0 |
| jose4j | 0.9.5 | 0.9.6 |
| jdom2 | 2.0.6 | 2.0.6.1 |
| bcprov-jdk18on, bcpkix-jdk18on | 1.79 | 1.86 |
| bcutil-jdk18on | alineación | 1.86 |

Se agregan constraints en buildscript/classpath, no dependencias de runtime de la app. No se aplica force ni se excluyen hallazgos. Las constraints se deben retirar cuando el plugin solicite versiones corregidas de forma nativa; confirmar el grafo seleccionado, compatibilidad y nuevo OSV. La versión del código es 0.10.1.
Fuentes: avisos GHSA de los dos baselines, Maven Central y documentación de Gradle. Guava: https://github.com/google/guava/releases/tag/v33.7.2 ; Bouncy Castle: https://central.sonatype.com/artifact/org.bouncycastle/bcprov-jdk18on/1.86

### Dependabot y concurrencia
- PR #15 exige Gradle 9.6.0 y no es compatible con el wrapper actual; PR #16 no resolvió compose-compiler-gradle-plugin 2.5.0. No fusionarlos aisladamente.
- CI ahora tiene un grupo por ref; únicamente una nueva revisión del mismo PR puede cancelar la anterior. Main no cancela a otros PR.
- Dependabot conserva programación semanal; agrupa parches del toolchain, actualizaciones AndroidX y el par upload/download-artifact. Se posponen propuestas rutinarias de versiones mayores/menores de AGP/Kotlin hasta revisarlas como un conjunto compatible; el escaneo OSV continúa siendo obligatorio y bloquea cualquier hallazgo. No hay auto-merge ni excepciones OSV.
- Los PR de bots ya existentes pueden necesitar rebase o recreación tras fusionar esta corrección. Los cambios de configuración no son evidencia de que sus builds hayan pasado.

Validación: `./gradlew buildEnvironment`, `./gradlew :core:engine:test :app:lintDebug :app:assembleDebug`, inventario/OSV y emulador. Pendiente demostrar que todos los parches resuelven y no hay errores de ABI en AGP.

## v0.11.0 — persistencia (11–15)
- Baseline v0.10.1: PR #19 y main en verde, 234 coordenadas y cero coincidencias OSV, 18 tests Android aprobados. [CI](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48654177566).
- EditorDraft guarda las ediciones aplicadas al formulario, incluso nombre provisional vacío. Cada cambio se encola fuera de main; una revisión antigua no puede sobrescribir la configuración confirmada. El bloqueo del PIN no se relaja. Si Android mata el proceso antes de confirmar la última escritura, puede perderse esa última edición; los cambios dentro de un diálogo aún no aplicado no se recuperan.
- Guardado explícito confirma biblioteca y elimina borrador en la misma transacción. Un borrador solo se restaura si su base coincide con el evento activo.
- Respaldo JSON v1 de configuración, máximo 512 KiB y 20 eventos. Excluye credenciales, historial, fotos y referencias a fotos. Restauración aditiva con IDs nuevos, sin sobrescribir eventos. Usar selector de Android; no permisos adicionales.
- Pruebas instrumentadas de restauración, borrador y límites. Pendiente primera ejecución.

## Rendimiento (16–20)
- Caché acotada StageAssets, texturas/miniaturas preparadas fuera de main para ambos escenarios. No se reciclan bitmaps compartidos.
- Audio asíncrono con liberación ante cancelación. Botón de inicio espera textura; revelación conserva duración después de confirmar la escritura final.
- Filtros memorizados y clave de textura independiente de opciones no visuales. Pruebas de caché y protocolo [PERFORMANCE-QA](PERFORMANCE-QA.md). Mediciones físicas de FPS, memoria, CPU y arranque pendientes.

## v0.12.0 — identidad y administrador (21–30)
Base v0.11.0: PR #21 fusionado, CI main aprobado, 234 coordenadas sin coincidencias OSV, 24 pruebas Android aprobadas. [CI](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48656544041) y [emulador](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48656205895).
- 21–25: tokens, tipografía, shapes, marca, icono adaptativo, splash Android, componentes reutilizables, animación de estado, semántica y contraste. Ver DESIGN-SYSTEM.md; QA de dispositivos y TalkBack pendiente.
- 26–30: dashboard con cifras reales, acceso a crear evento, asistente de tres pasos y seis plantillas reutilizables, configuración y vista previa, herramientas y estadísticas de resultados confirmados. No agrega campos de participantes o inventario que aún no existen.
- Tests StudioTemplatesTest y EventWizardUiTest: plantillas, métricas, contraste, flujo completo y cancelación.
- Tareas 19–20: mediciones físicas y optimización adicional siguen abiertas; no confundir compilación con rendimiento validado.

## v0.12.1 — corrección de Lint
PR #22 fusionado. El workflow instrumentado aprobó 29/29 pruebas (https://github.com/cponce123com-create/ruletea.pe/actions/runs/48657823539). Android CI falló en `:app:lintDebug`, `NewApi` de `android:windowLightNavigationBar` en `res/values/styles.xml` (requiere API 27; minSdk 26), con 19 advertencias adicionales. El escaneo OSV se omitió por dependencia del build (https://github.com/cponce123com-create/ruletea.pe/actions/runs/48657953014/job/149550773107). Se elimina solo el atributo redundante: el tema conserva la apariencia oscura por defecto y MainActivity ya aplica `isAppearanceLightNavigationBars=false` con WindowCompat. Se mantiene minSdk 26, splash v31 y todos los gates. Verificar `./gradlew :app:lintDebug :app:assembleDebug`, CI completo e instrumentación. QA física API 26/27 pendiente; las advertencias se revisarán individualmente sin silenciar Lint.

## v0.13.0 — editor y gráficos (31–40)
Base v0.12.1: PR #23 fusionado, build/lint/SAST/OSV en verde ([CI main](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48659033957)), instrumentación aprobada ([Android](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48658932700)). Implementadas edición múltiple, ordenación, selector HEX/RGB, distribución y vista ampliada; refinamiento del cilindro, acabados, puntero y luz estática. OpenGL evaluado y diferido sin datos de FPS. Ver [EDITOR-GRAPHICS](EDITOR-GRAPHICS.md). No se declara aprobada v0.13.0 antes de CI ni se completan mediciones físicas pendientes.

## v0.14.0 — escenario y audio (41–50)
PR #24 fusionado; CI falló por `Long` asignado a `Paint.color` (https://github.com/cponce123com-create/ruletea.pe/actions/runs/48660540017/job/149559944404). Primer commit del nuevo PR convierte el literal ARGB a Int sin alterar bits. Se incorporan composición adaptable, fondos configurables, transición de resultado, salida externa, muestras originales, mezclador y narración española local; controles de foco y ciclo de vida. Ver [STAGE-AV](STAGE-AV.md). Nuevos tests JVM y Android. No se declara la validación del lote 4/5 ni de rendimiento físico antes del CI del nuevo commit y QA correspondiente.

### Corrección de compilación de pruebas v0.14.0
El PR #25 falló en `:app:compileDebugAndroidTestKotlin` (AdvancedEditorUiTest.kt, líneas 30 y 44). En la versión de Compose del proyecto, `performTextReplacement` devuelve Unit; `performImeAction` requiere SemanticsNodeInteraction. Se separan las dos llamadas, manteniendo las aserciones, los casos de color y reordenamiento y la acción IME. No se excluyen pruebas ni se cambian dependencias. Evidencia: [Android CI](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48661615470/job/149563923977) e [instrumentación](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48661615482/job/149563767116). Verificar `./gradlew :app:compileDebugAndroidTestKotlin :core:engine:test :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest` y OSV. Nueva validación pendiente.

## v0.15.0 — gestión (51–60)
Base: último commit validado del PR #25, Android CI y OSV aprobados (234 coordenadas, cero coincidencias), 36 pruebas instrumentadas aprobadas. [CI](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48663095833) · [Android](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48663095877). El PR #25 aún no se había fusionado; se desarrolla sobre su commit validado. Implementados catálogo, stock, participantes, entregas, cierre, CSV y marca pública, con salida externa read-only. Diseño remoto documentado, no se habilita red ni se afirman comandos remotos probados. Ver [EVENT-OPERATIONS](EVENT-OPERATIONS.md). Nuevas pruebas pendientes de CI.

## v0.16 — seguridad, estrés y DevSecOps
v0.15 validada: [main CI](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48665915484), [instrumentación 40/40](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48665694956); 234 coordenadas OSV sin coincidencias. Se implementa cifrado Keystore para operaciones, núcleo de sesiones remotas no conectado, pruebas de estrés, cobertura líneas/ramas y SBOM separado por ámbito. Ver [QUALITY-GATES](QUALITY-GATES.md), [REMOTE-CONTROL](REMOTE-CONTROL.md). Resultados de v0.16 pendientes de CI, transporte y pruebas físicas pendientes.

## v0.17 — distribución y auditoría
Base v0.16 validada, PR #27 fusionado. CI main 48667820569: 44 tests JVM, 98,4 % líneas/73,0 % ramas, 234 coordenadas/0 coincidencias OSV y 85 runtime; instrumentación 48667664598: 43 tests. Se corrigen mutaciones de eventos cerrados y snapshots obsoletos; se prepara el candidato sin firma, lint release, smoke en emulador, validación de identidad y firma manual con certificado esperado. Ver RELEASE.md y RELEASE-AUDIT.md. No se declara aprobado CI nuevo ni firmado un release de producción. No hay transporte remoto, respaldo integral ni QA física cerrados.

## v0.18 — respaldo cifrado
Base v0.17 validada en main: [CI](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48670005197), [instrumentación y smoke release](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48670005365). 44 JVM, 43 instrumentadas, 98,4 % líneas/73,0 % ramas, 234 coordenadas/0 OSV. Se implementa respaldo por evento con AES-GCM y PBKDF2, IDs preservados, operaciones re-cifradas en destino, miniaturas verificadas y restauración no destructiva. Pruebas nuevas y CI v0.18 pendientes. Ver ENCRYPTED-BACKUP.md. No se afirma transporte remoto ni firma definitiva ni respaldo de todo el dispositivo.

## v0.19 — lote 9: control remoto local
Base PR #29 fusionada: [CI](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48671820081), [Android](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48671820192). 47 JVM, 48 instrumentadas, 98,7 % líneas/73,4 % ramas, 234 Maven/0 OSV. Se incorpora invitación canónica, TLS fijado con Keystore, confirmación presencial, protocolo acotado, estado/mandos y revocación por lifecycle, dos permisos normales allowlistados. Tres pruebas JVM y cuatro instrumentadas nuevas, además de tests de manifiesto. Sin nuevas dependencias ni servicios externos. CI del lote y QA física de Wi-Fi pendientes. Ver REMOTE-CONTROL.md. Pendientes de plan: lotes 10–14 (escenario, UI, rendimiento, auditoría y firma).

### Corrección CI v0.19
El primer SAST del PR #30 falló en `test_security_tools.SecurityToolsTest.test_manifest_rejects_network_permission`, que aún exigía prohibir INTERNET (regla de la versión offline anterior). [Registro](https://github.com/cponce123com-create/ruletea.pe/actions/runs/48674367836/job/149608391221). Se conserva la prueba, actualizada para rechazar CHANGE_WIFI_STATE; el manifiesto ahora también rechaza permisos duplicados y exige los dos permisos normales del mando. Las pruebas negativas verifican permisos ausentes, duplicados y no autorizados, servicios exportados y cleartext. No se silencia SAST ni se amplía la lista de permisos. Nueva validación pendiente.
