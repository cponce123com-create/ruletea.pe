# Fase 3 — interfaz aprobada y comprobaciones

## Diseño y decisiones
- Inicio con una única acción principal «Girar ruleta» que abre el escenario preparado; el giro efectivo siempre requiere la acción explícita en el escenario. Configurar evento abre Modalidad > Premios > Participantes > Revisar.
- Inicio, Eventos, Ganadores y Más; editor, ajustes, historial, respaldo, mando, marca, cierre y entregas siguen accesibles. La navegación se adapta a fuente ampliada. Volver al asistente exige guardar o descartar el borrador del editor.
- La modalidad se guarda explícitamente antes de avanzar. Las comprobaciones de pasos consultan el mismo dominio y plan vigente; nunca reemplazan los guards del repositorio o escenario. En premios, los participantes son opcionales. Las casillas y el inventario siguen siendo entidades distintas: crear un obsequio usa una casilla existente; «Diseño de casillas» permite añadirla.
- Pegar lista: un nombre por línea, vista previa, espacios disponibles, avisos de nombres inválidos y posibles duplicados incluso frente a retirados. Duplicados se conservan si el organizador los confirma; no se recorta ni registra parcialmente. Un comando de dominio guarda el lote completo en el mismo registro cifrado. No cambia el formato de datos.
- El escenario amplía la rueda y el resultado, botón de 60 dp, controles secundarios plegables y administrador separado de pantalla pública. Se mantiene el enlace local durante giros si ya existe. No se modifica la selección, persistencia previa al giro, Keystore, PIN, TLS ni el respaldo cifrado.
- Componentes separados en ui/home, ui/setup, ui/prizes, ui/participants, ui/winners, ui/stage y ui/components. Se conserva el paquete Kotlin para minimizar cambios.

## Pruebas físicas (pendientes)
1. Desde Inicio, comprobar el estado real del evento y que Girar ruleta abre un escenario sin iniciar una selección automáticamente. Crear/cambiar/duplicar evento en Eventos; consultar ganadores y Más.
2. Configurar las cuatro modalidades. Cambiar modalidad sin guardar: Continuar deshabilitado. Guardar, editar casillas, volver y revisar. Intentar avanzar con 0, 1, 61 elegibles o premio retirado. Completar la segunda mitad de la modalidad mixta sin cambiar la persona.
3. Pegar nombres con espacios, líneas vacías, duplicados (incluidos nombres de retirados) y nombres de 61 caracteres; revisar, cancelar, confirmar duplicados intencionales y verificar números. Buscar por nombre o número; editar/retirar/reactivar. Reiniciar y comprobar el lote cifrado.
4. En escenario, confirmar botón grande, ganador legible, fotos, controles secundarios, pantalla externa sin botones, mando local, regreso al PIN y recuperación de rondas. Probar durante un cambio de configuración.
5. 320/360/411/600 dp, portrait/landscape y multiventana; escala de fuente 1, 1.5, 2, TalkBack, teclado, notch, contraste de temas y tamaño táctil. No certificar accesibilidad visual sin pruebas físicas.
6. Actualizar una instalación con certificado compatible y datos de prueba. Exportar/restaurar respaldo antiguo, verificar fotos, historial, PIN y ganadores.
7. CI y pruebas instrumentadas API 36; mantener cobertura 75% líneas / 60% ramas. No fusionar hasta aprobación.

## Límites
Las pruebas físicas de las fases anteriores siguen pendientes. La propuesta de pantalla se implementa con componentes Compose y el renderer existente, no se incluye un motor gráfico nuevo. La navegación interna no realiza operaciones de almacenamiento por sí sola. La duplicidad de nombres no demuestra identidad; se permiten homónimos. El botón principal no realiza pagos ni apuestas.

## v1.0.4 — ajustes de la interfaz aprobada
Mantiene los accesos Inicio, Eventos, Ganadores, Más y asistente. Añade lista de casillas accesible; con alta densidad se conservan números/prefijos originales únicos o se muestran referencias de posición. El resultado usa la etiqueta íntegra de la casilla (sin alterar el nombre previamente truncado por límites de datos del dominio); no se publica el nombre de un participante en modo numérico. La acción principal queda fija si cabe; si no, se muestra al comienzo del scroll. Los controles administrativos siguen plegables y alcanzables; al iniciar/revelar vuelve arriba. Secciones de gestión compactas en poca altura/fuente grande, controles agrupados se apilan, se añade semántica y avisos. Pruebas instrumentadas de acción visible a escala 2, leyenda y renderer; pruebas nominales de contraste. Requiere comprobar físicamente TalkBack, fuentes, pantallas y contrastes reales (incluidos gradientes y movimiento), no solo valores ARGB.
