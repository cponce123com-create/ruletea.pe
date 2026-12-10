# Ruletea.pe
Estudio Android para demostraciones de ruleta y sorteos gratuitos.

## v0.5.0
Administrador local con PIN, biblioteca de 20 eventos, editor individual de 2–60 casillas, cinco temas, imágenes opcionales por casilla, historial CSV. Escenario horizontal 2.5D con fases temporizadas, estilos de presentación, sonido sintético, volumen y movimiento reducido. Salida de solo lectura a pantallas compatibles con Android Presentation.

## Compilar
Java 17, Gradle 8.9, Android SDK 35:
`gradle :core:engine:test :app:lintDebug :app:assembleDebug`
GitHub Actions publica el APK debug cuando pasan las verificaciones.
Las imágenes se guardan localmente como miniaturas; no se suben a un servidor. No incluye pagos ni apuestas. El historial es local, no inviolable. No hay recuperación remota del PIN.
[Plan de trabajo](docs/ROADMAP.md)
