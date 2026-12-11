# Arquitectura y decisiones — v0.9.0

## Límites
```
app (Android)
  Compose: AdminScreen, LiveStage, PinScreen
  Coordinación: MainActivity, dispatchers y ciclo de vida
  Adaptadores: ShowStore (JSON/SharedPreferences), PinStore + PinVault
  Recursos: ImageAssets, StageAudio, WheelRenderer, ExternalStage
               |
               v
core/engine (Kotlin/JVM, sin Android)
  WheelConfig / Segment / EventLimits
  WheelSelector -> WheelEngine (SecureRandom)
  PrepareRound -> PreparedRound / RoundRecord
  RoundRepository (puerto) / RoundLedger
  PinAttemptState / AdminPin
  ShowTiming / PresentationTimeline / WheelProjection / AssetRules
```
La UI no decide resultados. PrepareRound obtiene un índice y construye un registro; el repositorio confirma su persistencia antes de la animación. La pantalla externa consume un snapshot de solo lectura. La variante de selección se abstrae con WheelSelector; el motor por defecto sigue siendo uniforme y no existe selector configurable desde el admin. No introducir variantes que impliquen pagos/apuestas o manipulación de resultados.

### ADR-01: Keystore
AES-GCM con clave local del sistema, manteniendo PBKDF2 y migrando el formato anterior. Se evita agregar AndroidX Security Crypto y dependencias de ejecución. La clave puede estar respaldada por hardware según el dispositivo; no se garantiza. No se guarda el PIN original. Error de clave/ciphertext: bloquear, sin reset implícito.

### ADR-02: preferencias y durabilidad
apply() para cambios normales de configuración; commit() justificado exclusivamente para migración/credenciales/contador de intentos, inicialización durable, confirmación antes de borrar miniaturas y transición del registro antes de presentar una ronda. Todas esas rutas se invocan desde Dispatchers.IO en la app. Las pruebas pueden usar commit() para verificar persistencia. Un fallo de commit() puede modificar memoria aunque no disco; se cierra el acceso o se impiden nuevas rondas. Datos malformados: conservarlos y bloquear las operaciones afectadas; no sobrescribir con datos demo. El historial visible se limita a 100 resultados.

### ADR-03: Room, no todavía
Con 20 eventos, hasta 60 casillas por evento y 100 registros, JSON acotado es suficiente para la demo. Room aportaría transacciones, consultas, índices y migraciones, a cambio de esquema/KSP y dependencia. Considerarlo si se amplía el límite de historial, aparecen consultas complejas, varios escritores o inventario relacional. Migración futura: copiar en transacción, validar cantidades e IDs, conservar origen hasta confirmar. No realizarla sin pruebas de upgrade.

### ADR-04: DI incremental
Inyección manual por constructor: PinStore recibe Context/nombre de preferencias/alias para tests; ShowStore recibe SharedPreferences; PrepareRound recibe WheelSelector; RoundRepository separa contrato de implementación. No se incorpora Hilt/Koin. Próxima extracción si crecen pantallas: ViewModel/StateFlow y repositorios de eventos e imágenes con interfaces específicas. Se preserva el paquete actual para evitar un refactor masivo.

### ADR-05: rendimiento
La carga inicial, Keystore, recuperación y lecturas del historial en flujos de escritura, importación/limpieza de imágenes, exportación y miniaturas de UI se ejecutan en IO. Persistencia normal usa apply(), pero la serialización acotada de eventos aún ocurre en UI. La generación de textura de la rueda y creación de audio aún pueden hacer trabajo en main; medir con StrictMode/Perfetto y trasladar a un caché de preparación si se observa jank. Evitar liberar bitmaps mientras otra pantalla los dibuja. El renderer es Canvas con proyección, no OpenGL.

### ADR-06: verificaciones
Gradle Wrapper 9.4.1 oficial, SHA-256 fijado de distribución y JAR; acciones fijadas a commit. JaCoCo core/engine, 70% de líneas como umbral inicial, no cobertura UI. Semgrep con reglas locales de alcance limitado y OSV sobre coordenadas Maven efectivamente resueltas, incluidas transitivas de configuraciones seleccionadas y classpaths de buildscript que expone Gradle; no garantiza cobertura de todas las herramientas, plugins o vulnerabilidades. Sin telemetría de Semgrep; OSV recibe solo coordenadas de dependencias. Escaneo sin resultado no es aprobado. Tests instrumentados en runner API 36/KVM; si el entorno no dispone de KVM o imagen, la ejecución falla con diagnóstico, nunca se confunde con un test aprobado.

## Límites operativos
Sin pagos, cuentas remotas, servicios de nube ni auditoría certificada; la red propia es opt-in local para mando. El historial local se puede alterar en un dispositivo comprometido. PIN sin recuperación remota; no se garantiza restauración tras pérdida de la clave. No hay firma de producción configurada. Pendientes: medir rendimiento, ejecutar QA en teléfonos y pantalla externa, revisar dependencias/AGP y considerar Room cuando se justifique.

## Actualización v0.10
AGP 9.2.1 con Kotlin integrado y KGP 2.4.21; Gradle 9.4.1, JDK 17. Inventario de componentes con procedencia por configuración. Véase [remediación](REMEDIATION.md).

### ADR-07: Studio state and explicit saves (v0.10)
StudioViewModel owns the saved event library, navigation, history and operation state as StateFlow. StudioRepository centralizes IO, PIN adapter, export, images and round persistence. MainActivity handles authentication session, launchers and window policy; it no longer serializes or opens files. The editable draft remains local to AdminScreen for now (process-death draft restoration is task 12). Explicit saves are durable commits on IO because a confirmation must reflect disk persistence; a stage opens only after success. Storage errors are mapped to fixed user messages without leaking exception contents. A failed final journal write does not publish a confirmed winner or allow another round. More granular ViewModels are deferred until the state of each section actually requires independent lifetimes.

### ADR-08: borrador y respaldo (v0.11)
El borrador de edición del evento activo incluye la base y valor editado; se guarda en segundo plano mediante la revisión monotónica y Mutex del ViewModel. El guardado explícito confirma biblioteca y elimina el borrador en una sola escritura. La pérdida del proceso antes de la última confirmación puede perder esa edición. Los respaldos JSON v1 son portables de configuración, no restauran imágenes, historial ni credenciales; límite 512 KiB/20 eventos e importación aditiva con IDs nuevos.

### ADR-09: recursos de presentación
StageAssets concentra texturas y fotos en LRU de 24 + 8 MiB; preparación en IO y uso de referencias no recicladas por renderers. La UI muestra preparación y deshabilita el inicio hasta cargar textura. Audio con vida útil de coroutine y liberación no cancelable. El presupuesto de caché no equivale al total de memoria del proceso. Ver PERFORMANCE-QA.md.

### ADR-10: Studio Pro (v0.12)
StudioTokens/StudioTheme y componentes comunes separan identidad del administrador de ShowSettings. EventTemplate construye configuraciones válidas de dominio y EventWizard solo las entrega al flujo de guardado al confirmar; no modifica directamente preferencias ni motor. StudioActivitySummary deriva métricas de los registros retenidos, no persiste contadores paralelos. Contraste de colores planos evaluado en tests; falta revisión visual física. Icono adaptativo y splash nativos sin dependencias adicionales.

### ADR-11: edición masiva y render incremental (v0.13)
WheelEditing y SegmentEdit son funciones puras de core/engine, sin acceso a persistencia ni selección aleatoria. El editor Compose usa IDs de borrador, aplica cambios al flujo existente y no modifica resultados ya registrados. La lista de reordenamiento es provisional hasta confirmar. El render mantiene proyección Canvas y cachés de v0.11; geometría y shaders se crean por renderer, no por frame. OpenGL ES queda sujeto a profiling físico y comparación de costo/beneficio.

### ADR-12: composición y audio del escenario (v0.14)
StageLayout es una función geométrica pura usada por la pantalla externa. StageBackdropRenderer comparte arte estático entre Compose y Android Presentation. StagePanel consume estado confirmado, sin selección ni persistencia. StageMix y StageBackground son campos compatibles hacia atrás en JSON de eventos. StageAudio reproduce muestras originales locales y StageNarrator solo frases genéricas mediante voz española instalada; ambos se subordinan al foco de audio y al ciclo de vida. No hay nueva dependencia de runtime ni permiso de red. La pantalla externa no tiene control ni audio duplicado. Ver STAGE-AV.md.

### ADR-13: operaciones de eventos (v0.15)
EventOperations/commands en JVM no seleccionan resultados. EventOperationsStore conserva datos separados por evento, JSON versionado y commit durable; el repositorio valida contra historial real, protege referencias de fotos y evita eliminación de eventos con registros. El ViewModel serializa mutaciones, controla el cierre y comparte únicamente EventBranding con presentación. Reporte con códigos, sin alias; backup de configuración excluye operaciones. No se incorpora Room ni red todavía; revisar si crece el tamaño y medir antes de migrar. Ver EVENT-OPERATIONS.md.

### ADR-14: cifrado y verificación (v0.16)
EventOperationsVault separa la clave de gestión de la del PIN y usa AES-GCM con AAD por evento. EventOperationsStore conserva esquema JSON interno v1 dentro de sobre v2, migra en IO y no vuelve a plaintext ante corrupción; el repositorio serializa operaciones por instancia. RemoteSessionGate es dominio sin transporte; solo se conecta la reserva de inicio local al escenario, sin aprobación de sesiones ni red. La evidencia de CI separa inventario total de Maven y release-runtime con SBOM CycloneDX 1.6, y JaCoCo mide líneas y ramas. Ver QUALITY-GATES.md y REMOTE-CONTROL.md.

### ADR-15: eventos cerrados y distribución (v0.17)
El repositorio compara eventos cerrados contra el snapshot guardado y bloquea cambios y borradores. La UI de configuración ofrece consulta y acciones globales; duplicar genera otro ID. Las mutaciones basadas en bibliotecas capturadas comprueban el estado persistido. CI construye APK release sin firma, y un flujo manual separado firma exclusivamente el candidato de main con checks exitosos; la clave de distribución pertenece al propietario. Ver RELEASE.md.

### ADR-16: respaldo portable cifrado (v0.18)
BackupEnvelope en JVM cifra registros acotados con PBKDF2/AES-GCM y AAD por índice. EventBackup en app coordina codecs existentes, validación de referencias y miniaturas por hash, preserva IDs y evita sobrescritura. ShowStore confirma biblioteca/historial y operaciones cifradas mediante un editor común después de instalar fotos. La contraseña es independiente del PIN y el repositorio realiza IO; se limpia en el ViewModel al terminar. No es backup global ni transacción entre archivos/preferencias. Ver ENCRYPTED-BACKUP.md.

### ADR-17: mando local autenticado (v0.19)
LanInvitation/LanWire y RemoteSessionGate mantienen dominio puro y protocolo binario fijo. RemoteTlsIdentity usa Keystore efímero; RemoteHostTransport y RemoteClientTransport limitan su vida al escenario o pantalla de mando. El enlace Wi-Fi se selecciona explícitamente, verificación de huella previa a prueba de posesión, confirmación de anfitrión antes de aprobar y despacho en Main al mismo guard de inicio. No hay transporte de datos de gestión ni selección remota de resultados. INTERNET/ACCESS_NETWORK_STATE son los únicos permisos añadidos; sin servicio exportado. Ver REMOTE-CONTROL.md.

### ADR-18: fase 1 — elegibilidad e historial
El registro de participantes es append-only hasta el límite global de 500; el índice original + 1 es el número permanente. Retirar y reactivar no renumeran. Las modalidades automáticas requieren entre 2 y 60 elegibles; más de 60 o menos de 2 bloquean el giro. Excluir ganadores está activado por defecto y considera premios confirmados y entregas históricas, no recuperaciones interrumpidas ni la primera mitad de un giro mixto. Los obsequios conservan identificador, estado y etiquetas anteriores; el plan resuelve etiquetas vigentes y omite retirados sin alterar las casillas guardadas. Las entregas anteriores conservan su etiqueta original. El JSON de operaciones v4 se escribe dentro del mismo sobre Keystore y sigue leyendo v1–v3. El respaldo portable conserva su formato: la restauración muestra las rondas que saldrían del historial global de 100, revalida el plan y no recorta archivos de ganadores por evento. No se cambia SecureRandom, la escritura previa a animar, PIN, TLS ni permisos.

### Fase 2 — continuidad de presentación y seguridad
StageRoundSession, retenida en StudioViewModel, congela el plan y el índice elegido una sola vez y confirma la selección antes de animar. La UI avanza la misma línea temporal monotónica mediante frames y espera la confirmación durable antes de revelar; una recreación solo vuelve a conectar la UI. No retiene recursos de Activity. Si el proceso muere, sigue vigente la recuperación durable, sin volver a sortear. PinVault conserva AES-GCM/Keystore y usa payload v2 autenticado, con lectura v1; PinAttemptState mide elapsedRealtime por arranque. Los selectores OpenDocument/CreateDocument usan una autorización efímera y de un solo uso. Se generan CSV/JSON en memoria y el RTB cifrado en caché privada antes de escribir un documento nuevo; se verifica lectura posterior. No se agregan permisos. compileSdk/targetSdk 36; minSdk sigue 26.

### Fase 3 — flujo y componentes
SetupStep y setupIssue describen requisitos de preparación sin elegir resultados ni escribir datos. MainActivity conecta las pantallas con los comandos y el guardado durable ya existentes; los borradores de casillas siguen en StudioViewModel/EditorDraft, y la modalidad se guarda antes de continuar. RegisterBatch valida capacidad e IDs y añade la lista completa con un solo guardado cifrado de operaciones v4. ParticipantBatch hace una vista previa local y acotada; los nombres repetidos requieren confirmación explícita en la UI, no se deduplican automáticamente. Las tarjetas, edición, Inicio, pasos y StagePanel/ResultPresentation viven en archivos separados con el mismo paquete. No hay cambio de persistencia, selección, seguridad ni permisos. Ver PHASE-3-QA.md.

### v1.0.1 — proyección de inventario
PrizeInventory deriva reservas, adjudicaciones y entregas sin contador mutable; EventOperations valida stock previo al inicio y DrawModes proyecta casillas elegibles y foto predeterminada. El mismo stageRound atómico persiste la reserva con el journal. La transición a REVEALED o RECOVERED cambia la proyección sin otro commit. El JSON v5 conserva hasta 100 filas antiguas sin archivo; reconcileLegacyAwards las retiene de forma idempotente antes de recuperación/recorte, y el respaldo cifrado conserva el nuevo campo. No se añaden permisos, red, dependencias o cambios criptográficos. El aislamiento entre instancias y fallos de escritura generales se tratan en el siguiente lote.

### v1.0.2 — sesión y escritura confirmada
StudioStorageRegistry centraliza adaptadores, monitor y StorageWriteGate por namespace dentro del proceso. Cada StudioRepository reclama un token exclusivo antes de abrir/migrar/recuperar; StudioViewModel lo retiene durante cambios de configuración y lo libera en onCleared. Una segunda ventana no recibe datos ni puede recuperar la ronda. La liberación no bloquea Main: el siguiente propietario entra bajo el mismo monitor después de finalizar la IO previa. Un giro en curso impide guardar, recuperar, cerrar, importar o limpiar. El diario y el archivo se comprueban al abrir y confirmar; la ronda legacy sin ficha se recupera como antes. beginPlanned compara todo el plan con el plan autorizado actual. El bloqueo de escritura confirmada cubre biblioteca, borradores, diario, restauración y operaciones; se conserva al cambiar de handle y no se limpia en el proceso. Una commit(false) puede haber cambiado memoria; se prohíbe leerla, exportar o borrar referencias. ImageAssets sincroniza archivo temporal y valida coincidencia de contenido en destino existente. No es una garantía de atomicidad de archivos y preferencias frente a cortes eléctricos; los archivos huérfanos pueden limpiarse cuando el almacenamiento es sano. El PIN mantiene su protección propia. No hay multiproceso declarado; el protocolo es intraproceso. El ViewModel rechaza acciones nuevas no autenticadas; una ronda previamente iniciada se puede confirmar aun con la administración bloqueada. Solo un selector coincidente, dentro del margen y con equipo desbloqueado habilita entrega de URI; de otro modo cancela sin aplicar cambios. No se cambia el sobre, JSON v5, TLS ni permisos.

La comprobación del diario incluye colisiones globales de IDs en archivos de ganadores aunque hayan salido de las 100 rondas; un conflicto bloquea la sesión sin borrar registros. La limpieza y la importación de fotos también exigen ausencia de borrador guardado. La comprobación de coherencia recorre los eventos guardados al comenzar y confirmar; su coste en bibliotecas máximas debe medirse en el lote de rendimiento.

### v1.0.3 — administración y archivado
ParticipantDirectory mantiene índices por ID, nombre normalizado NFC/caso/espacios y número de la lista original. ParticipantBatch comparte la política de comparación; la UI pide confirmación de homónimos en inscripción individual, edición, lote y selección/alta de ganador del escenario. No cambia identidad ni formato guardado. EventOverview proyecta pendientes controlados, no controlados, falta de stock y registros sin ID, y permite filtrar inventario y entregas; el cierre irreversible conserva su semántica. EventBackup.archive solo se ejecuta por la sesión propietaria, sin ronda ni borrador, en evento cerrado. El documento nuevo se verifica por checksum, se vuelve a autenticar el RTB y se compara configuración, operaciones, historial y bytes de fotos con el estado vigente. Solo después, la transacción de preferencias retira la configuración, claves cifradas de ese evento y sus filas de historial general; conserva los otros eventos y crea un evento vacío con ID nuevo si era el último. No se borran fotos ni claves Keystore. El respaldo es el archivo recuperable, no una copia invisible interna. Fallo de lectura/autenticación no retira datos; commit incierto activa gate de v1.0.2, no afirmar éxito y conservar respaldo. Restauración usa RTB existente y controles de colisión/capacidad. No cambian JSON v5 ni formato RTB. La protección no garantiza que un proveedor conserve el documento indefinidamente después de verificarlo.

### v1.0.4 — presentación y accesibilidad
WheelFace es una proyección visual pura: hasta 36 casillas se muestran etiquetas; 37–60 usan números originales únicos, prefijos originales únicos o referencias por posición, con leyenda explícita y texto completo de resultado. La referencia no es un número de participante ni un nuevo identificador persistido. WheelViewport ajusta el radio con límites conservadores de cara, profundidad, puntero, sombra y zoom máximo, y limita flexión del puntero según tamaño angular. StageViewport decide composición y espacio para panel en dp según fuente. StagePanel prioriza fase/resultado, vuelve al inicio de scroll en las transiciones y fija la acción principal cuando hay suficiente altura; en ventanas extremadamente bajas la sitúa al inicio del área desplazable. El externo usa la misma proyección visual y envuelve resultados mediante StaticLayout cacheado por contenido/viewport, sin seleccionar ni modificar datos. StudioPair apila controles y métricas estrechos, encabezado de gestión compacto, descripción de estado/selección, leyenda textual y avisos live region. Sin cambios de motor, permisos, cifrado, datos o reglas de giro. No hay certificado de accesibilidad o medición física; revisar efectos reales en lote 5.
