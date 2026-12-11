# Ruletea.pe

[![Android CI](https://github.com/cponce123com-create/ruletea.pe/actions/workflows/android.yml/badge.svg)](https://github.com/cponce123com-create/ruletea.pe/actions/workflows/android.yml)
[![Instrumented tests](https://github.com/cponce123com-create/ruletea.pe/actions/workflows/instrumented.yml/badge.svg)](https://github.com/cponce123com-create/ruletea.pe/actions/workflows/instrumented.yml)
[![Coverage gate: 75% line / 60% branch](https://img.shields.io/badge/coverage%20gate-75%25%20lines%20%2F%2060%25%20branches-blue)](https://github.com/cponce123com-create/ruletea.pe/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)

Estudio Android local, sin servicios en la nube, para organizar eventos de premios y sorteos gratuitos. Sin pagos ni apuestas.

## Fase 1 — lógica de eventos
Edición y retiro sin eliminación de participantes y obsequios, números permanentes, exclusión de ganadores por defecto y límite de 60 elegibles por giro. La restauración permite combinar historiales mayores de 100 rondas con revisión y confirmación explícita antes de recortar el historial general. Conserva los registros de gestión de cada evento. [Detalles de respaldo](docs/ENCRYPTED-BACKUP.md).

## v0.19.1
Lenguaje orientado a eventos reales, acción Girar ruleta y fichas numeradas con recuadro de premio. Próximos flujos de ganadores y modalidades: [Producto y eventos](docs/PRODUCT-EVENTS.md).

## v0.19.0
Interfaz Studio (Inicio, Ruleta, Ajustes, Historial), biblioteca de hasta 20 eventos, 2–60 casillas, imágenes, temas, cámaras y materiales, audio, seis fases, salida Android Presentation, CSV e historial recuperable. PIN administrativo cifrado con Keystore; migración de credenciales anteriores sin pedir un PIN nuevo. El acceso se bloquea si no puede autenticarse el almacenamiento.

Borrador recuperable y respaldo JSON de configuración (no fotos, historial ni PIN). Recursos gráficos/audio preparados de forma asíncrona y caché LRU acotada. [Pruebas de rendimiento](docs/PERFORMANCE-QA.md).

Studio Pro: sistema de diseño, icono adaptativo, splash de Android, métricas del historial local y asistente de tres pasos con seis plantillas. [Sistema de diseño](docs/DESIGN-SYSTEM.md).

Editor avanzado: selección múltiple, orden por arrastre visible y destino numérico, color HEX/RGB, distribución, zoom y rotación de vista previa. Aro, canto, puntero y sombreado refinados. [Editor y gráficos](docs/EDITOR-GRAPHICS.md).

Escenario audiovisual con panel adaptable, fondos temáticos, tarjeta de resultado, música original y narración española local opcional, con volúmenes independientes y foco de audio. [Escenario y audio](docs/STAGE-AV.md).

Gestión gratuita de eventos: catálogo con fotos, participantes por alias, stock, entregas vinculadas a rondas confirmadas, cierre y reporte CSV; marca pública. [Gestión de eventos](docs/EVENT-OPERATIONS.md). Sin pagos ni inscripciones de red.

v0.16: cifrado de operaciones mediante Android Keystore, pruebas de estrés del motor, umbral de cobertura de 75 % de líneas y 60 % de ramas, y SBOM Maven en CycloneDX 1.6. [Controles de calidad](docs/QUALITY-GATES.md). La reserva de inicio local y remoto comparte el mismo guard.

v0.17: eventos cerrados de solo lectura, validación de cambios obsoletos, compilación y lint de release, candidato sin firma, prueba de arranque en emulador y flujo manual de firma. [Distribución](docs/RELEASE.md) · [Auditoría de preparación](docs/RELEASE-AUDIT.md).

v0.18: respaldo portable cifrado por evento (.rtb), con configuración, operaciones, historial retenido y miniaturas internas. Conserva IDs y evita sobrescritura de eventos. [Respaldo cifrado](docs/ENCRYPTED-BACKUP.md).

v0.19: mando remoto opt-in en la misma Wi-Fi, TLS con certificado efímero fijado en invitación privada, autorización presencial y estado sincronizado. [Control remoto](docs/REMOTE-CONTROL.md). El motor y los datos de gestión permanecen locales.

## Arquitectura
- `app`: Compose, ciclo de vida, persistencia, Keystore, recursos y presentación.
- `core/engine`: dominio JVM, selección uniforme con SecureRandom, cronología, límites, preparación de ronda y contrato de repositorio.
- `ci`: reglas de seguridad, inventario de dependencias, validación y ejecución reproducible.
[Arquitectura y ADR](docs/ARCHITECTURE.md).

## Compilar y verificar
Java 17, Android SDK 36, build-tools 36.0.0. Gradle Wrapper 9.4.1 versionado con checksum oficial.
```bash
./gradlew :core:engine:test :app:lintDebug :app:assembleDebug
./gradlew :core:engine:jacocoTestReport :core:engine:jacocoTestCoverageVerification
./gradlew :app:assembleDebugAndroidTest :app:lintRelease :app:assembleRelease
# Con emulador o teléfono conectado:
./gradlew :app:connectedDebugAndroidTest
```
En Windows usa `gradlew.bat`. Los informes JaCoCo HTML/XML quedan en `core/engine/build/reports/jacoco/test/`. El badge de cobertura indica el umbral exigido (75 % de líneas y 60 % de ramas del dominio), no un porcentaje medido. CI muestra la medición y conserva los informes.

## Seguridad y CI
Remediación: v0.10.0 redujo OSV de 61 a 10 coincidencias de compilación. v0.10.1 incorporó constraints dirigidas al classpath del build. La base v0.16.0 validada registra 44 tests JVM, 43 tests instrumentados, 98,4 % de líneas, 73,0 % de ramas y 0 coincidencias OSV de 234 coordenadas. Los resultados no certifican v0.17.0.  [línea base y plan](docs/REMEDIATION.md). El inventario incluye ámbitos y dependientes directos; el escaneo no omite hallazgos.

```bash
python3 -m unittest discover -s ci -p 'test_*.py'
python3 -m pip install semgrep==1.189.0
semgrep scan --config ci/semgrep.yml --error --strict --metrics=off app/src/main core/engine/src/main
./gradlew -I ci/dependencies.init.gradle writeResolvedDependencies
python3 ci/scan_dependencies.py build/security/resolved-dependencies.tsv
```
Android CI ejecuta tests JVM, cobertura, lint debug/release, APK debug, candidato release sin firma, compilación instrumentada, validación del manifiesto de release y escaneos. El workflow instrumentado ejecuta tests en API 36 en PR, push a main y manualmente, más instalación/arranque del release con firma temporal exclusiva del emulador; requiere KVM. La generación del APK no implica que todos los jobs de seguridad/emulador estén aprobados. Consulta [Security](SECURITY.md).

## Limitaciones
Historial local acotado, no inviolable; RECOVERED conserva una selección de presentación interrumpida. PIN sin recuperación remota; pérdida de clave implica bloqueo. La rueda usa geometría proyectada Canvas, no motor GPU 3D. Pantallas compatibles con Android Presentation, sin Chromecast nativo. La firma del propietario requiere configuración del entorno release-signing. No hay publicación automática ni control remoto por Internet. El mando local requiere una red compatible y QA en dos dispositivos. El respaldo cifrado es por evento y no incluye PIN, claves del dispositivo, borradores ni historial ya expulsado.

[Roadmap](docs/ROADMAP.md) · [QA visual](docs/UI-QA.md) · [Contribuir](CONTRIBUTING.md) · [Licencia Apache-2.0](LICENSE)

Los archivos del Gradle Wrapper conservan sus avisos originales; véase `gradle/wrapper/UPSTREAM-LICENSE.txt`.

## Fase 2 — correcciones técnicas
Orientación EXIF, sesión de giro retenida al recrear la Activity, espera de PIN creciente basada en tiempo transcurrido, retorno breve de selectores, exportación a documentos nuevos con verificación de contenido y SDK objetivo 36. Consultar las condiciones y pruebas físicas en docs/PHASE-2-QA.md.

## Fase 3 — interfaz y flujo guiado
Inicio con acción principal, Eventos/Ganadores/Más, asistente Modalidad > Premios > Participantes > Revisar, registro masivo local con advertencias de homónimos, y escenario con controles discretos. Las comprobaciones usan el plan de sorteo existente. Ver [QA y decisiones](docs/PHASE-3-QA.md).

## v0.24.0 — optimización y auditoría (validada en CI)
Gestor de ganadores con índices locales y búsqueda por número original; confirmación durable antes de cerrar la inscripción masiva. Auditoría y criterios de salida para APK firmado: [RELEASE-AUDIT](docs/RELEASE-AUDIT.md). Aún no es la versión definitiva ni una certificación de QA física.

## v1.0.0 — candidato de distribución
La identidad de compilación pasa a 1.0.0 (versionCode 28), manteniendo pe.ruletea.app, minSdk 26 y targetSdk 36. No es una publicación definitiva: requiere CI de esta revisión, firma con el certificado del propietario y comprobación en dispositivo físico. La base 0.24.0 superó 74 pruebas JVM, 72 instrumentadas y cobertura del motor de 98,6 % líneas / 74,6 % ramas; 234 coordenadas Maven sin coincidencias OSV y SAST sin hallazgos. Consulta [distribución](docs/RELEASE.md) y [registro de aceptación](docs/V1-RELEASE-QA.md).

## v1.0.1 — inventario y fotografías (PR aprobado)
Los obsequios con inventario reservan una unidad en la misma escritura que la ronda pendiente. Una confirmación adjudica la unidad; una recuperación sin confirmación libera la reserva sin repetir el giro. Entregar no descuenta dos veces. Las casillas agotadas o retiradas se excluyen del próximo plan, las fotos propias prevalecen y el catálogo ofrece una foto predeterminada. Los premios sin inventario permanecen repetibles. Consulta [gestión de eventos](docs/EVENT-OPERATIONS.md) y [remediación v1.1](docs/V1.1-REMEDIATION.md).

## v1.0.2 — integridad y sesión exclusiva (PR aprobado)
Un único conjunto de adaptadores por almacén y propietario por proceso. La recuperación no puede ejecutarse desde una segunda ventana mientras hay una sesión viva. Los commits no confirmados bloquean lecturas y escrituras de gestión hasta reiniciar el proceso. Se valida el plan exacto antes del giro, coherencia de diario/archivo y el retorno autenticado de selectores. Las fotos se sincronizan a disco antes de guardar referencias. Sin cambios de formato ni criptografía. Ver [remediación](docs/V1.1-REMEDIATION.md).

## v1.0.3 — administración profesional (PR aprobado)
Directorio con número permanente y búsqueda normalizada, confirmación de posibles homónimos al inscribir o adjudicar, filtros y resumen de entregas, cierre informado. Los eventos cerrados pueden archivarse en un documento RTB nuevo autenticado y comparado con el evento y sus fotos antes de retirar los registros locales. Conserva el archivo y su contraseña. No se limpia automáticamente ninguna foto. Ver [remediación](docs/V1.1-REMEDIATION.md).

## v1.0.4 — escenario e interfaz adaptativa (candidato)
La rueda de 37–60 casillas usa códigos legibles con lista consultable; los números originales se conservan, y el resultado completo no cambia. El botón principal se mantiene accesible, el panel prioriza resultado y cuenta regresiva, y las ventanas estrechas/fuentes grandes reorganizan controles. Se ajustan perspectiva, puntero y zoom; la pantalla externa envuelve las etiquetas largas. No cambia la selección ni el almacenamiento. Ver [remediación](docs/V1.1-REMEDIATION.md).

## Ruletea web — primera etapa
Sitio estático para cargar en el navegador la configuración JSON exportada desde Android y girar una ruleta independiente. Los giros web no sincronizan inventario ni ganadores con la app. Instrucciones, límites y despliegue: [web/README.md](web/README.md).

## Pantalla web en vivo
El escenario Android puede publicar una proyección temporal de solo lectura en un servicio Render. La app controla y confirma los giros. La sesión requiere Internet y se pierde al reiniciar el servicio. Instrucciones, privacidad y límites: [live/README.md](live/README.md).

La web ofrece conexión por código temporal de seis dígitos y una ruleta sencilla independiente de veinticinco segundos. Consultar condiciones de privacidad y funcionamiento en [la guía en vivo](live/README.md).

## Registro presencial en prueba
La página de prueba local permite registrar participantes y fichas de S/ 0,50 en ocho opciones y ensayar una rueda de 54 casillas. El historial depende del navegador y no hay autenticación ni pagos; el respaldo local no está cifrado. No es apta para operaciones con dinero real. Ver [límites y reglas](docs/PRESENCIAL-BASE.md).
