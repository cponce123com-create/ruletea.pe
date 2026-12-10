# v0.13.0 — editor y gráficos (tareas 31–40)

## Editor
- Selección múltiple por identificador estable de borrador. Seleccionar resultados visibles, todos o ninguno; el contador incluye selecciones ocultas por búsqueda. Cambio explícito de etiqueta, color opaco RGB o quitar referencia de imagen. No borra originales, no cambia el número de casillas. El guardado durable y la recuperación de borrador se mantienen.
- Ordenación en diálogo separado. Arrastre por asa con pulsación larga entre filas visibles; selección + destino numérico o flechas para mover a cualquier posición. Cancelar no modifica el borrador. No se implementa autoscroll durante el arrastre en esta versión; usar destino numérico para movimientos largos.
- Selector HEX de seis dígitos, paleta y canales RGB. No acepta transparencia ni aplica una entrada inválida. El mismo componente sirve para edición individual y múltiple.
- Distribución: paleta del tema y separación determinista de etiquetas repetidas. Conserva el multiconjunto de casillas, colores e imágenes al ordenar (la acción de paleta sí cambia colores). No garantiza separación perfecta si una etiqueta domina ni en la unión circular. Se mantienen las seis plantillas de v0.12.
- Vista previa ampliable hasta 250%, rotación manual por gesto o slider y restablecimiento. La vista usa la textura existente (el zoom no genera una textura de mayor resolución); no ejecuta ni registra sorteos.
- Las operaciones de edición se aplican al borrador y requieren guardado explícito antes de presentarse. La selección de resultados del motor sigue siendo uniforme por casilla mediante SecureRandom.

## Render
- Conserva WheelProjection y la transformación de la cara; el cilindro incorpora canto con tres bandas de material y sombreado precalculado.
- Aro metálico con labios concéntricos, divisores acordes al acabado, remaches con sombra y reflejo, centro con anillo metálico y sombreado radial menos intenso.
- Puntero con carcasa y eje fijos, palanca flexible y sombra. La punta en reposo permanece en el centro de las doce en coordenadas de la cara; el resultado seleccionado no se modifica.
- Sombra suave y reflejo ambiental estático; no se añade un motor de iluminación dinámica ni una dependencia de GPU. Los mismos recursos se comparten con la pantalla externa, preservando la caché acotada.
- Evaluación OpenGL ES: no migrar todavía. Canvas ya usa bitmaps precalculados y perfiles de calidad. OpenGL implicaría shaders, gestión de contexto, texturas, ciclo de vida y segunda pantalla adicionales; solo avanzar si FrameTimeline/Perfetto muestra un cuello de botella gráfico persistente en el teléfono de referencia. Sin mediciones no se puede afirmar superioridad.

## Validación
- JVM: WheelEditingTest — límites 2–60, conservación de elementos, RGB estricto y cambios selectivos.
- Android: AdvancedEditorUiTest — validación de edición múltiple, reordenamiento y cancelación. WheelRendererTest — render de 2/24/60 casillas, tres cámaras y tres acabados; conserva el índice y balance del Canvas. No es una prueba de fidelidad visual ni de FPS.
- QA física: arrastrar arriba/abajo con listas largas, probar búsqueda y selección múltiple, colores de alto contraste, zoom y lectura, 2/60 casillas, todas las cámaras y materiales, pantalla externa, puntero alineado al resultado, movimiento reducido, fuente ampliada. Ejecutar PERFORMANCE-QA.md y comparar con v0.12.1.
- Verificar `./gradlew :core:engine:test :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest`. CI y mediciones físicas pendientes.
