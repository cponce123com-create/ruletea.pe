# Ruletea.pe
Estudio Android para demostraciones de ruleta y sorteos gratuitos.

## v0.7.0
Administrador local con PIN, hasta 20 eventos, 2–60 casillas, temas, imágenes y limpieza de miniaturas. Rueda con geometría cilíndrica proyectada, perfiles gráficos, seis fases, audio y salida Android Presentation. Historial local con ID de ronda, recuperación de resultado preseleccionado tras interrupción y CSV con estado.

## Compilar y verificar
Java 17, Gradle 8.9, Android SDK 35:
`gradle :core:engine:test :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest`
Con dispositivo o emulador conectado: `gradle :app:connectedDebugAndroidTest`.
CI publica el APK de depuración tras las verificaciones; compilar pruebas instrumentadas no equivale a ejecutarlas.
No incluye pagos ni apuestas. El historial no es inviolable; RECOVERED significa que se conservó el resultado de una presentación interrumpida. No hay recuperación remota del PIN.
[Plan de trabajo](docs/ROADMAP.md)
