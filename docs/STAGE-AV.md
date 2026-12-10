# v0.14.0 — Escenario y audio (41–50)

## Escenario
- Composición adaptable: horizontal con rueda y panel lateral; disposición vertical para ventanas estrechas o casi cuadradas. El panel tiene desplazamiento vertical de respaldo para fuentes grandes y alturas limitadas.
- Tres opciones de fondo: Temático, Estudio de luces y Minimalista. Temático genera motivos estáticos distintos para Navidad, Selva, Gala, Océano y Festival. Sin imágenes externas, nuevas dependencias ni descargas. Con efectos desactivados queda el fondo base.
- Panel con título, seis indicadores de fase, cuenta regresiva, estado de confirmación y controles accesibles. Las tarjetas de resultado usan transición breve de opacidad/escala y mantienen las presentaciones existentes. No hay animación adicional con movimiento reducido o efectos desactivados.
- Android Presentation comparte el fondo y la estética del panel, usa StageLayout para orientar la rueda y solo lee ExternalFrame. No ejecuta el motor, audio ni comandos. No es una réplica exacta de cada transición de Compose.
- El resultado aparece únicamente tras confirmar la escritura final. No se cambia la selección uniforme, duración configurada ni estado de recuperación. Se borra el resultado anterior al iniciar otra ronda.

## Audio
- Efectos mecánicos sintéticos y confirmación, generados por el código original PresentationAudio. Música de ambiente: bucle PCM de cuatro segundos, original y discreto, sin pistas comerciales. Música y narración desactivadas inicialmente.
- Tres controles de volumen: efectos, música, narración. StageMix y StageBackground se guardan en cada evento, borrador y respaldo JSON; archivos antiguos conservan sus opciones y reciben valores por defecto.
- SoundPool prepara las muestras fuera de main, mantiene un único bucle ambiental y se libera al salir. AudioFocusRequest solo durante la ronda en primer plano. Se detiene todo audio al perder foco o salir de primer plano; el audio no determina el resultado.
- Narración con TextToSpeech de Android: solo voces españolas instaladas que el motor informa como locales, preferencia Perú cuando exista. Si no hay una voz local disponible, el escenario continúa sin narración. Se utilizan únicamente frases fijas de inicio y resultado confirmado; no se envían títulos, nombres, etiquetas, PIN ni historial al servicio de voz. El motor TTS instalado es de terceros o del sistema y su comportamiento interno no se certifica aquí.
- Visibilidad de paquete TTS mediante queries/intent. No se agrega permiso INTERNET, almacenamiento ni componentes exportados. No se inicia descarga de voces ni se usa servicio remoto. El sistema puede denegar foco; en ese caso no se reproduce audio.
- Referencias: https://developer.android.com/media/optimize/audio-focus y https://developer.android.com/reference/android/speech/tts/TextToSpeech.

## Verificación
- StagePresentationTest: geometría de 6 proporciones y entradas inválidas, cabecera y tamaño PCM, determinismo y extremos silenciosos.
- StageAvTest: persistencia del mezclador y fondo (incluye borrador y respaldo); render opaco de los 15 fondos.
- StagePanelUiTest: inicio deshabilitado sin textura, ausencia de resultado confirmado durante giro y aparición al recibir el resultado confirmado.
- Ejecutar `./gradlew :core:engine:test :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest`.
- QA física pendiente: teléfono pequeño y grande, tablet, proyector 16:9, pantalla 4:3 y desconexión externa; texto ampliado; todas las temáticas; voz española instalada/ausente; niveles de volumen 0/100; interrupción por otra aplicación y regreso; 10/45/90 segundos; movimiento reducido; errores de almacenamiento; medir FPS, memoria y audio con PERFORMANCE-QA.md. No se afirma calidad acústica, fluidez o sincronización física antes de medir.
