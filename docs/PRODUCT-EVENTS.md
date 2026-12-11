# Ruletea.pe — producto orientado a eventos

## Identidad y alcance
Ruletea.pe organiza eventos reales, no únicamente demostraciones. El modo de uso actual es una ruleta de premios gratuita, local y sin apuestas. Cambiar el lenguaje de escenario, mando, asistente y voz. El PR v0.19.1 aplica este cambio y fichas de casilla con número permanente y recuadro de premio; las otras propuestas siguientes son especificación, no funcionalidades implementadas.

## Flujo principal
Inicio > Mis eventos / Crear evento. Asistente: modalidad, nombre/tema (Navidad u otro), opciones, reglas y revisión. Un evento abierto tiene accesos a Preparar, Girar, Ganadores y Resumen. Ajustes avanzados (audio, proyección, mando, seguridad y respaldo) secundarios; no mezclar el trabajo de organizar un evento con configurar la aplicación. Mantener los eventos existentes y migrar por defecto a premios.

## Modalidades propuestas
- Premios: cada casilla tiene número estable dentro del sorteo, etiqueta y color, foto opcional; una persona recibe el premio elegido aleatoriamente. El organizador puede elegir/registrar persona antes de girar o identificarla después; también permitir modo de giro libre sin nombre, claramente pendiente de asignación. Separar adjudicación de entrega física.
- Participantes: nombres o números gratuitos asignados a personas, con un premio definido de antemano; solo entradas asignadas y elegibles participan. Puede definirse una única participación por persona o varias entradas gratuitas bajo reglas públicas. Las casillas de igual tamaño representan una oportunidad cada una. Mostrar nombre/número ganador.
- Mixta: secuencia de selección de participante y luego de premio; guardar ambas rondas asociadas en una adjudicación única. Nunca editar un resultado confirmado.
- Cualquier extensión a rifas con venta de participaciones o dinero apostado requiere una revisión legal y de distribución separada, permisos y cumplimiento del organizador. No añadir cobros, saldo, venta de números, apuestas ni premios financiados por apuestas en este ciclo. Se puede definir un premio aportado por el organizador sin pago para participar.

## Fichas y geometría
2–60 casillas actualmente; 26, 40 y 50 están soportadas. Ficha numerada, campo de nombre, foto, color y cantidad (si aplica). Importación masiva por líneas; vista previa y búsqueda. Cuando hay muchas casillas, usar numeración y texto abreviado legible; mostrar etiqueta completa al detenerse, sin desplazar puntero ni alterar geometría. No eliminar ni duplicar casillas silenciosamente. No dibujar zonas ganadoras distintas de las reales.

## Ganadores — diseño de implementación
1. Selector rápido antes de girar: persona existente o nombre/alias nuevo. Configurable por evento: obligatorio antes, asignación después o giro libre. No proyectar nombres sin opción explícita; mantener nombres en almacenamiento local cifrado. Si se exige nombre antes, el inicio remoto respeta la misma preparación; no transmite datos de participantes.
2. Al iniciar, persistir identificación de ronda y referencia de participante junto con el registro pendiente antes del movimiento. No guardar nombres privados en el historial no cifrado. Recuperar estado ante interrupción; no redibujar ni confundir recuperado con confirmado.
3. Mostrar resultado completo, nombre si autorizado y acción Registrar ganador cuando falta asignación. Persistir adjudicación de forma idempotente por roundId; si se repite pulsación, no crear otro registro. El ganador no equivale a una entrega física. Estados: sin asignar, adjudicado, entregado (y recuperación no confirmada separada). Debe poder asignarse luego desde el gestor sin cambiar premio; registrar correcciones auditables, no eliminar trazabilidad.
4. Manager de ganadores: buscar por nombre/premio/número, filtros por estado, resumen por evento (rondas, ganadores, premios adjudicados, entregados y disponibles), exportación CSV y futura plantilla PDF. Exportar nombres solo mediante opción explícita del organizador; por defecto códigos. Integrar respaldo cifrado; no depender del historial global de 100 rondas para retener adjudicaciones, evaluar límites de almacenamiento y migraciones compatibles.
5. Inventario: opcional por evento. Reglas visibles de repetición (repetible, no repetir casillas, cantidad limitada). No descontar doble ni permitir stock negativo. Si se agota un premio con exclusión activada, recalcular y mostrar solo casillas elegibles antes de iniciar el siguiente giro; prohibir cambios mientras la ronda está activa. Conservar índice/ID original e identidad de premio. No cambiar reglas sin dejar constancia. Si se agotan todos, bloquear inicio y mostrar resumen.

## Orden de desarrollo revisado
- v0.19.1: lenguaje de producto y fichas numeradas (este PR).
- Próximo lote: flujo de premios, participantes antes/después, registro de ganadores durable, resumen y respaldo. Pruebas de interrupción, duplicados, stock, salida externa, mando y actualización.
- Siguiente: modalidad de participantes y entradas numeradas gratuitas, luego modo mixto de dos ruedas. Migración por defecto, selección uniforme, reglas transparentes, tests deterministas y regresión de todos los modos.
- Después: interfaz simplificada, escenarios cinematográficos, optimización, QA física, auditoría y APK firmado. Reordenar los lotes restantes sin cancelar los controles anteriores.

## Criterio de aceptación
Evento de prueba Navidad con 50 casillas, participante por giro, resultados confirmados guardados, identificación posterior cuando corresponda, resumen consistente tras reiniciar, distinción entregado/adjudicado, reporte y respaldo restaurado. Pruebas de 26/40/50/60 casillas, fuentes ampliadas, ausencia de participantes, cierre, giro remoto y recuperación. No declarar terminado el manager ni los nuevos modos hasta implementarlos y validar CI.

## Implementación v0.20.0 — pendiente de validación
Registro cifrado antes del giro, transición atómica a confirmado o recuperado, límite de 500 resultados por evento, gestor con filtros, asignación antes/después y reporte por códigos. Los giros anteriores descartados no se reconstruyen. Quedan reglas de stock y repetición, correcciones auditables, exportación nominal/PDF y pruebas físicas. No se transmiten nombres al mando ni a la salida externa.
