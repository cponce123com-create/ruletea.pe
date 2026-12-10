# Ruletea.pe
Estudio Android para demostraciones de ruleta y sorteos gratuitos.

## v0.6.0
Administrador con PIN, biblioteca de 20 eventos, 2–60 casillas, temas e imágenes locales, historial CSV. Escenario con seis fases, sonido, movimiento reducido y salida compatible con Android Presentation. Rueda con geometría cilíndrica proyectada en perspectiva, tres cámaras, tres acabados y tres perfiles gráficos. Renderer Canvas compartido; no es un motor 3D OpenGL.

## Compilar
Java 17, Gradle 8.9, Android SDK 35:
`gradle :core:engine:test :app:lintDebug :app:assembleDebug`
GitHub Actions publica el APK debug tras las verificaciones. No incluye pagos ni apuestas. Historial y PIN locales, sin recuperación remota.
[Plan de trabajo](docs/ROADMAP.md)
