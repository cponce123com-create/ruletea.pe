# Ruletea.pe
Estudio Android para demostraciones de ruleta y sorteos gratuitos.
## v0.3.0
Administrador con PIN local, biblioteca de 20 eventos, editor individual de 2–60 casillas, cinco temas, previsualización e historial exportable. Escenario horizontal inmersivo 2.5D, animación con seis fases y efectos básicos. No incluye pagos ni apuestas.
## Compilar
Java 17, Gradle 8.9, Android SDK 35:
`gradle :core:engine:test :app:lintDebug :app:assembleDebug`
El CI publica el APK debug tras pasar las verificaciones. El PIN protege el acceso normal de la interfaz, no un dispositivo comprometido. No hay recuperación remota.
[Plan de trabajo](docs/ROADMAP.md)
