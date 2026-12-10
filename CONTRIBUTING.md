# Contribuir
1. Crea una rama desde main y delimita el cambio.
2. Usa Java 17, Android SDK 35 y el Gradle Wrapper versionado.
3. Mantén core/engine libre de Android, Compose y persistencia. Introduce dependencias solo si aportan valor demostrado.
4. Añade tests de regresión; ejecuta `./gradlew :core:engine:test :core:engine:jacocoTestCoverageVerification :app:lintDebug :app:assembleDebug`.
5. Con emulador o dispositivo: `./gradlew :app:connectedDebugAndroidTest`. Consulta docs/UI-QA.md.
6. Abre un PR con motivo, archivos, comandos ejecutados, resultados, riesgos y capturas si cambia UI. No mezcles cambios de formato con lógica.
7. No incluyas secretos, datos reales, APK, pagos ni apuestas. Reporta vulnerabilidades según SECURITY.md.

Los cambios se distribuyen bajo Apache-2.0; se conservan las licencias y avisos de terceros.
