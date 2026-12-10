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
