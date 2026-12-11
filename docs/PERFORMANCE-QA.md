# Rendimiento v0.11 — protocolo de medición
## Cambios
- Texturas y fotos se preparan en Dispatchers.IO, tanto en Compose como Android Presentation. Las operaciones del renderer usan una textura ya preparada.
- Cachés LRU en proceso: 24 MiB de texturas + 8 MiB de miniaturas; claves por campos visuales y resolución cuantizada en pasos de 32 px. No se llama recycle() sobre bitmaps compartidos. Los objetos retenidos por renderers activos pueden superar el presupuesto del caché; no es un límite de heap.
- La importación y limpieza invalidan las cachés. No se modifica el resultado por cambios visuales.
- Audio SoundPool y creación/liberación de archivos fuera de main; liberación segura incluso con cancelación de composición. Los efectos son opcionales.
- El botón de inicio espera la textura local. Una demora en guardar el resultado no consume la duración de revelación. El escenario externo consume el estado principal y prepara recursos de forma independiente.
- Filtros del administrador memorizados, textura independiente del título, sonido y duración.
## Medición inicial automatizada
StageAssetsTest comprueba identidad de caché, límites y retención segura. Registra tiempos frío/caliente en logcat (RuleteaPerf); son tiempos del emulador o dispositivo ejecutor, no una medición de FPS ni un benchmark comparativo validado.
## Dispositivo físico (pendiente)
1. Instalar APK debug, documentar modelo, versión Android, frecuencia y perfil gráfico.
2. Configurar 60 casillas, 45 s, con y sin imágenes/sonido; probar cámaras y pantalla externa.
3. Antes del recorrido: adb shell dumpsys gfxinfo pe.ruletea.app reset
4. Ejecutar 10 rondas y consultar adb shell dumpsys gfxinfo pe.ruletea.app framestats
5. Capturar adb shell dumpsys meminfo pe.ruletea.app; repetir tras 100 rondas y regreso al administrador.
6. Medir arranque frío con Android Studio/Perfetto y documentar mediana/p95; usar FrameTimeline para jank (API compatible).
7. Comparar con v0.10.1 en el mismo equipo y misma configuración.
Metas: 60 FPS en dispositivo de referencia, p95 cercano al presupuesto de 16.7 ms a 60 Hz, sin crecimiento sostenido de memoria ni cierres en 100 rondas. No declaradas alcanzadas. Preparación de geometría del renderer, layout y Canvas todavía en main; medir antes de migrar a OpenGL.

## v0.24.0 — gestor de registros
EventOverview construye una proyección de participantes, tickets, obsequios/alias, ganadores y entregas una vez por cambio de operaciones/historial. Las búsquedas y filtros reutilizan índices en memoria; no se escanea toda la lista de participantes/entregas por cada resultado. Se conserva prioridad del archivo de ganadores y entregas antiguas. No hay mediciones comparativas físicas aún: ejecutar el protocolo anterior y buscar/filtrar eventos de 500 inscritos y 500 resultados/entregas.

## v1.0.4 — geometría de presentación
WheelViewport conserva márgenes de zoom/puntero/proyección en tamaños variables; WheelFace limita texto denso y omite miniaturas de cara en más de 36 casillas (como antes), conserva imagen en resultado. Resultados externos multilinea cacheados. Pruebas de geometría y renderer no son benchmarks. Medir 2/26/40/50/60, 320–600 dp, 1/1.5/2 de fuente, perfiles y cámaras en el mismo dispositivo antes de declarar una mejora de rendimiento o legibilidad a distancia.
