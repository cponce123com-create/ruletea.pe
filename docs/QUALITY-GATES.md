# v0.16.0 — seguridad y calidad

## Base comprobada
PR #26 fusionado: Android CI en main 48665915484, 40 pruebas Android aprobadas en 48665694956 y 234 coordenadas sin coincidencias OSV en 48665694950. Estos resultados pertenecen a v0.15, no prueban v0.16.

## Pruebas deterministas
EngineStressTest ejecuta 100 000 geometrías de giro reproducibles, todos los intervalos de 10 a 90 segundos, 10 000 transiciones del registro acotado y 500 entregas. No son 100 000 sorteos reales ni una certificación estadística; el motor SecureRandom permanece intacto. RemoteSessionGateTest comprueba sesión, token, secuencias, concurrencia y cierre. EventOperationsVaultTest verifica migración, autenticidad y pérdida de clave.
La cobertura de core sube de 70 a 75 % de líneas y añade un mínimo de 60 % de ramas. La cobertura mide ejecución de código, no ausencia de defectos. No se mide todavía cobertura instrumentada de toda la app.

## Evidencias de CI
- quality-summary.json: recuentos JUnit y líneas/ramas de JaCoCo; falla con resultados vacíos, errores o umbral insuficiente.
- sbom-all.cdx.json: coordenadas Maven únicas resueltas en todos los ámbitos inspeccionados.
- sbom-release-runtime.cdx.json: solo coordenadas de releaseRuntimeClasspath.
- debug-apk.sha256: huella del APK debug generado; apksigner verifica su firma de depuración antes de publicar el artefacto. No es firma de publicación.
- El SBOM utiliza formato CycloneDX 1.6 y Package URL Maven; mantiene propiedades de ámbito y configuración. La tabla TSV de aristas sigue como evidencia separada. No afirma topología completa, licencias, huellas de cada dependencia, componentes no Maven ni composición binaria exacta. No se ha ejecutado un validador externo de esquema.
- Los archivos se publican en resolved-dependencies y se conservan con el análisis OSV. Semgrep sigue obligatorio; ninguna excepción nueva. Scripts Python cubiertos por unittest, sin dependencias nuevas de la app. El gate check_workflows.py rechaza referencias de acciones sin SHA de 40 caracteres; las acciones locales/otras formas no se admiten actualmente. No valida la confianza del contenido referenciado.

## Verificación
`./gradlew :core:engine:test :core:engine:jacocoTestCoverageVerification :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest`
`python3 -m unittest discover -s ci -p 'test_*.py'`
Ver Android CI, Android Instrumented Tests y artefactos. No fusionar una revisión no validada.
Pendientes: matriz física, pruebas del transporte remoto real, benchmark de CPU/memoria/FPS, respaldo cifrado integral y release firmado.

## Evidencia v0.16 validada y v0.17
PR #27/main: 44 tests JVM, 43 instrumentados en PR, 98,4 % líneas, 73,0 % ramas, SBOM 234 total/85 runtime, 0 coincidencias OSV. Ver RELEASE-AUDIT.md. El gate v0.17 añade lint y ensamblado release, candidato no depurable sin firma y smoke de instalación/arranque en emulador; todavía debe pasar CI. La firma manual del propietario y el QA físico son distintos.
