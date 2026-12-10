# Ruletea.pe
Estudio Android para demostraciones de ruleta y sorteos gratuitos.

## v0.4.0
Administrador local con PIN, biblioteca de 20 eventos, editor individual de 2–60 casillas, cinco temas, historial y CSV. Escenario horizontal 2.5D con seis fases temporizadas, tres estilos de presentación del resultado, sonido sintético, volumen y movimiento reducido. No incluye pagos ni apuestas.

## Compilar
Java 17, Gradle 8.9, Android SDK 35:
`gradle :core:engine:test :app:lintDebug :app:assembleDebug`
El CI publica el APK debug tras pasar las verificaciones. El historial y el acceso administrativo son locales. No hay recuperación remota.
[Plan de trabajo](docs/ROADMAP.md)
