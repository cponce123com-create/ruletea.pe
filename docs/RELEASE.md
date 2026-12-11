# Distribución Android — candidato v1.0.0

## Tres APK diferentes
- Debug: artifact ruletea-debug de Android CI. Útil para pruebas; firmado con clave de depuración del runner.
- Release candidato: artifact release-candidate, contiene APK sin firma, candidate.json con identidad, revisión y SHA-256, SBOM runtime y evidencia de calidad. No es instalable hasta firmarlo. No sustituye los gates de seguridad.
- Release firmado: artifact ruletea-signed-release, creado por Signed Android Release solo mediante workflow_dispatch en main. Contiene Ruletea.pe-vVERSION.apk, SHA256SUMS, release.json, SBOM y resumen de calidad. No publica un GitHub Release automáticamente.

## Configuración única por el propietario
1. En Settings > Environments crea release-signing. Restringe Deployment branches a main, añade revisión/aprobación si el plan lo permite y desactiva bypass si corresponde. Esta protección externa requiere configuración real, no viene dada por el YAML.
2. Utiliza la clave de distribución existente si ya hay una versión firmada. Si es la primera distribución, crea una clave exclusiva en tu propio equipo mediante Android Studio > Generate Signed Bundle / APK > Create new o keytool. Conserva una copia cifrada offline y las contraseñas en tu gestor. No reutilices una clave de otros proyectos.
3. Añade los siguientes **Environment secrets** al entorno release-signing:
   - RULETEA_KEYSTORE_B64: archivo JKS/PKCS12 codificado en Base64, sin saltos de línea. En PowerShell, `[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\ruta\ruletea.jks")) | Set-Clipboard` permite copiarlo directamente; limpia el portapapeles al terminar.
   - RULETEA_STORE_PASSWORD
   - RULETEA_KEY_ALIAS
   - RULETEA_KEY_PASSWORD
   No envíes estos valores por chat, commits, issues o logs.
4. Añade la **Environment variable** RULETEA_CERT_SHA256, huella SHA-256 del certificado de la clave esperada (no del archivo JKS). Consulta con `keytool -list -v -keystore ruletea.jks -alias TU_ALIAS`. Es información pública, pero se usa como ancla de identidad independiente.
5. Fusiona el PR validado. Comprueba que Android CI y Android Instrumented Tests del commit de main estén en verde. En Actions > Signed Android Release > Run workflow, selecciona main y ejecuta. Preflight rechaza revisiones sin los dos workflows exitosos de push a main y recupera el candidato del run exacto. La compilación no recibe credenciales de release. Se alinea el APK antes de firmar; apksigner verifica la firma, certificado, identidad y alineación final. No se conserva el JKS en el artefacto.
6. Descarga el artifact ruletea-signed-release. Para entregar el APK directamente sin ZIP, extrae el archivo .apk y adjúntalo como asset individual a un GitHub Release que crees como borrador para el commit exacto. Publica solo después de QA y aprobación del propietario. Verifica SHA256SUMS antes de instalar/distribuir.

## Actualización y conservación de datos
Android exige certificado compatible y versionCode no decreciente para actualizar una instalación existente. Un APK debug instalado puede tener otro certificado; no lo desinstales ni borres datos sin decidir cómo preservarlos. El respaldo JSON solo exporta configuración. Desde v0.18 existe un respaldo cifrado por evento que contiene operaciones, historial retenido y miniaturas; probar la recuperación antes de desinstalar. Ver ENCRYPTED-BACKUP.md. Los registros protegidos por Keystore no son portables a otro dispositivo por copia de preferencias. Una actualización firmada con la clave correcta debe probarse con datos reales de prueba antes de distribuir. En Google Play pueden regir requisitos adicionales de SDK objetivo, AAB y Play App Signing; este flujo es para APK directo, no certifica publicación en Play.

## Verificación técnica
`./gradlew :core:engine:test :app:lintDebug :app:lintRelease :app:assembleDebug :app:assembleRelease :app:connectedDebugAndroidTest`
`python3 -m unittest discover -s ci -p 'test_*.py'`
La instrumentación API 36 ejecuta una prueba de instalación/arranque de release con una clave efímera en un emulador desechable; esa firma no es distribuible y esa prueba no valida todo el escenario. La firma del propietario requiere configuración y ejecución posterior; no se afirma que exista un APK de producción firmado.

## Referencias
- https://developer.android.com/tools/apksigner
- https://developer.android.com/studio/publish/app-signing
- https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments
- https://cli.github.com/manual/gh_run_download

## Puerta de publicación v1.0.0
Identidad prevista: pe.ruletea.app, versión 1.0.0, código 28, minSdk 26, targetSdk 36. El workflow de firma obtiene el candidato exacto de main y exige ambas verificaciones en verde; las pruebas nuevas de Python comprueban revisión, versión, hash, certificado y alineación con herramientas simuladas (no sustituyen apksigner real). Firma para QA no equivale a autorización de publicación. Antes de crear un GitHub Release público, completa [V1-RELEASE-QA.md](V1-RELEASE-QA.md) para el APK exacto, incluida la prueba de actualización o migración segura desde una instalación de prueba. Si no está configurado el entorno, el propietario debe hacerlo mediante Settings > Environments > release-signing; después ejecuta Actions > Signed Android Release > Run workflow en main. Nunca uses una clave efímera de CI como clave de distribución. Si no hay una clave anterior, establece una nueva exclusivamente en el equipo del propietario y custódiala offline. No borres datos para resolver un conflicto de firma. El respaldo por evento no conserva PIN ni todos los registros históricos globales expulsados; revisa cada evento antes de cambiar de certificado.
