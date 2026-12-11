# Studio Pro — sistema de diseño v0.12.0

## Identidad
El administrador usa una identidad oscura independiente de Navidad, Selva, Gala, Océano y Festival. El escenario conserva sus ajustes anteriores. Marca vectorial original: rueda, segmentos dorados y verdes y puntero. Icono adaptativo para API 26+ y splash de Android para API 31+; sin demora artificial, sin nuevos SDK ni permisos.

## Tokens
| Token | Valor |
| --- | --- |
| Fondo | #10141D |
| Panel | #1A2230 |
| Panel elevado | #232E3D |
| Texto | #EFF3F8 |
| Texto secundario | #ABB8C8 |
| Acción principal | #F0C777 |
| Estado correcto | #86D4BB |
| Borde de control | #78899D |
| Radio pequeño/medio/grande | 9 / 14 / 22 dp |
| Margen y padding | 16 dp |
| Separación de secciones | 12 dp |
| Objetivo táctil | 48 dp |

StudioTokens centraliza Typography, Shapes y espacios. StudioTheme aplica la identidad en el host. StudioCard, StudioBrand, StudioStatus, StudioMetric y StudioChoice son reutilizables. Las animaciones de estado usan el escalado de animación de Compose. No se introducen fuentes remotas.

## Administrador
- Inicio: acceso a nuevo evento, vista previa del evento activo, contadores reales (eventos y rondas conservadas), confirmadas vs recuperadas y herramientas.
- El asistente tiene tres pasos: plantilla, configuración, revisión. Las seis plantillas son Desde cero, Chocolatada, Selva, Gala, Festival y Océano. Nombre, cantidad de casillas (2–60), duración (10–90 s) y tema son editables. Se crea un ID nuevo al confirmar. Cancelar no escribe eventos. Se conserva el máximo de 20 eventos, el bloqueo por borrador y el guardado durable existente.
- Historial: frecuencia de etiquetas confirmadas solo en el historial retenido (máximo global de 100), nunca probabilidades ni contadores acumulados. No simular participantes, inventario, ingresos o premios todavía inexistentes.
- Accesibilidad: encabezados semánticos, controles seleccionables, interruptores con etiqueta y estado, aviso de borrador, contraste de texto negro/blanco por luminancia para casillas y muestras. Prueba de contraste de colores planos; el sombreado del renderer requiere inspección visual. El dock de acciones se apila en anchos pequeños o escala de fuente >=1.4.
- Las opciones del escenario y almacenamiento permanecen disponibles desde las cuatro pestañas. No hay pagos ni apuestas.

## QA
Pruebas de plantillas, estadísticas, contraste y navegación del asistente. Revisar manualmente capturas en 320/360/411/600 dp, fuente 1.0/1.5/2.0, TalkBack, rotación, teclado, notch, icono adaptativo y arranque API 26/31/35. No afirmar validación visual completa hasta probar dispositivos.

## Fase 3 — navegación y escenario (candidato)
La propuesta aprobada mantiene los tokens oscuros y dorados. Inicio muestra el próximo plan y el estado real; la acción Girar ruleta abre el escenario. Navegación Inicio, Eventos, Ganadores y Más, con adaptación a fuente ampliada. Configurar evento encadena cuatro pasos, con estado, advertencia y acción fija. Las listas usan códigos estables, nombres, búsqueda y registro masivo con revisión. La rueda domina el escenario; resultado ampliado, botón de 60 dp y controles secundarios plegables. Pantalla externa de solo lectura. Ver PHASE-3-QA.md. No se afirma inspección visual física todavía.
