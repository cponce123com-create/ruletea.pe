# Ruletea.pe
Estudio Android nativo para demostraciones de ruletas y sorteos gratuitos de eventos solidarios.

## v0.2.0
Administrador local, tres temáticas, 2–60 casillas, duración de 10–90 segundos, previsualización y configuración persistente. Escenario horizontal inmersivo con perfil de movimiento, rueda con acabado 2.5D, puntero animado, sonidos básicos, iluminación, confeti e historial local.

## Compilación
JDK 17, Gradle 8.9, Android SDK 35. Ejecutar:
`gradle :core:engine:test :app:lintDebug :app:assembleDebug`
GitHub Actions publica el APK de depuración cuando la compilación y las verificaciones pasan.

Ver [plan de trabajo](docs/ROADMAP.md). Sin pagos ni apuestas. El historial es local y no inviolable. El acabado 2.5D no es un motor 3D real.
