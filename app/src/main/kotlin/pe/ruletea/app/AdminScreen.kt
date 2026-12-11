package pe.ruletea.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.ruletea.engine.EventOperations
import pe.ruletea.engine.DrawMode
import pe.ruletea.engine.Segment
import pe.ruletea.engine.RoundStatus
import pe.ruletea.engine.WheelConfig
import pe.ruletea.engine.WheelEditing
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlin.math.roundToInt

internal data class DraftSlot(val label:String,val color:Long,val key:String=UUID.randomUUID().toString(),val imageId:String?=null)

@Composable
internal fun AdminScreen(
    library: EventLibrary, history: List<ResultEntry>, pins: PinStore,
    save: (EventLibrary)->Unit, open: (EventLibrary)->Unit, lock: ()->Unit,
    export: (List<ResultEntry>)->Unit, exportStatus: String,
    pickImage: (Int)->Unit, imageStatus: String, cleanupImages: ()->Unit, journalStatus: String,
    page: StudioPage, navigate: (StudioPage)->Unit, saveBusy: Boolean=false, saveStatus: String="",
    restoredDraft: EditorDraft?=null, draftStatus: String="", onDraftChange: (ShowSettings,EditorDraft?)->Unit={_,_->},
    backupStatus: String="", backup: (Boolean)->Unit={}, manage: ()->Unit={}, eventClosed: Boolean=false, operationsExist: Boolean=false,
    secureBackup: (Boolean,CharArray)->Unit={_,secret->secret.fill(0.toChar())},remoteClient: ()->Unit={},
    operations: EventOperations?=null,openManager: ((OpsTab)->Unit)?=null
) {
    val settings=library.active
    val initial=remember(settings) { restoredDraft?.takeIf { it.isFor(settings) } }
    val initialValue=initial?.value ?: settings
    var title by remember(settings) { mutableStateOf(initial?.title ?: settings.wheel.title) }
    var seconds by remember(settings) { mutableFloatStateOf(initialValue.wheel.durationSeconds.toFloat()) }
    var slots by remember(settings) { mutableStateOf(initialValue.wheel.segments.map { DraftSlot(it.label,it.color,imageId=it.imageId) }) }
    var theme by remember(settings) { mutableStateOf(initialValue.theme) }
    var backdrop by remember(settings) { mutableStateOf(initialValue.backdrop) }
    var mix by remember(settings) { mutableStateOf(initialValue.mix) }
    var sound by remember(settings) { mutableStateOf(initialValue.sound) }
    var effects by remember(settings) { mutableStateOf(initialValue.effects) }
    var revealStyle by remember(settings) { mutableStateOf(initialValue.revealStyle) }
    var reducedMotion by remember(settings) { mutableStateOf(initialValue.reducedMotion) }
    var volume by remember(settings) { mutableIntStateOf(initialValue.volume) }
    var externalDisplay by remember(settings) { mutableStateOf(initialValue.externalDisplay) }
    var cameraView by remember(settings) { mutableStateOf(initialValue.cameraView) }
    var graphics by remember(settings) { mutableStateOf(initialValue.graphics) }
    var finish by remember(settings) { mutableStateOf(initialValue.finish) }
    var wizard by remember { mutableStateOf(false) }
    var restoreDialog by remember { mutableStateOf(false) }
    var secureDialog by remember { mutableStateOf<Boolean?>(null) }
    var deleteDialog by remember { mutableStateOf(false) }
    var cleanupDialog by remember { mutableStateOf(false) }
    var discardDialog by remember { mutableStateOf(false) }
    var lockDialog by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf(false) }
    var editKey by remember(settings.id) { mutableStateOf<String?>(null) }
    var status by remember(settings.id) { mutableStateOf("") }
    var query by remember(settings.id) { mutableStateOf("") }
    var bulkMode by remember(settings) { mutableStateOf(false) }
    var selectedKeys by remember(settings) { mutableStateOf(setOf<String>()) }
    var bulkDialog by remember(settings) { mutableStateOf(false) }
    var orderDialog by remember(settings) { mutableStateOf(false) }
    var previewDialog by remember(settings) { mutableStateOf(false) }
    var layoutDialog by remember(settings) { mutableStateOf(false) }
    var onlyCurrent by remember { mutableStateOf(true) }
    var advancedEditor by remember(settings.id) { mutableStateOf(false) }
    var advancedSettings by remember(settings.id) { mutableStateOf(false) }
    var productionTools by remember(settings.id) { mutableStateOf(false) }
    val currentHistory=remember(history,settings.id) { history.filter { it.eventId==settings.id } }
    val visibleHistory=if(onlyCurrent) currentHistory else history
    val activity=remember(history,settings.id) { StudioActivitySummary.from(history,settings.id) }
    val valid=title.isNotBlank() && title.trim().length<=80 && slots.size in 2..60 && slots.all { it.label.isNotBlank() && it.label.trim().length<=40 }
    fun draft()=ShowSettings(WheelConfig(title.trim().ifBlank { settings.wheel.title },slots.map { Segment(it.label.trim(),it.color,it.imageId) },seconds.roundToInt()),
        theme,sound,effects,settings.id,revealStyle,reducedMotion,volume,externalDisplay,cameraView,graphics,finish,backdrop,mix)
    val dirty=!valid || title!=settings.wheel.title || draft()!=settings
    val drawBlock=if(valid) studioDrawBlock(operations,draft().wheel) else null
    val managerEnabled=!dirty && !saveBusy
    fun openSection(section: OpsTab) { if(managerEnabled) { if(openManager!=null) openManager(section) else manage() } }
    fun notifyDraft() {
        status=""
        val snapshot=EditorDraft(settings,title,draft())
        onDraftChange(settings,snapshot.takeIf { it.dirty })
    }
    fun persist()=EventLibrary(library.events.map { if(it.id==settings.id) draft() else it },settings.id)
    fun reset() {
        title=settings.wheel.title;seconds=settings.wheel.durationSeconds.toFloat()
        slots=settings.wheel.segments.map { DraftSlot(it.label,it.color,imageId=it.imageId) }
        theme=settings.theme;sound=settings.sound;effects=settings.effects;revealStyle=settings.revealStyle
        reducedMotion=settings.reducedMotion;volume=settings.volume;externalDisplay=settings.externalDisplay
        cameraView=settings.cameraView;graphics=settings.graphics;finish=settings.finish;backdrop=settings.backdrop;mix=settings.mix;status="";bulkMode=false;selectedKeys=emptySet();onDraftChange(settings,null)
    }
    val filtered=remember(slots,query) { slots.withIndex().filter { (i,s) -> query.isBlank() || s.label.contains(query.trim(),ignoreCase=true) || (i+1).toString()==query.trim() } }
    val selectedCount=slots.count { it.key in selectedKeys }
    fun toggleSlot(key: String) { selectedKeys=if(key in selectedKeys) selectedKeys-key else selectedKeys+key }
    val homeScroll=rememberLazyListState()
    val editorScroll=rememberLazyListState()
    val settingsScroll=rememberLazyListState()
    val historyScroll=rememberLazyListState()
    BackHandler(page!=StudioPage.HOME || dirty) { if(page!=StudioPage.HOME) navigate(StudioPage.HOME) else lockDialog=true }

    Surface(Modifier.fillMaxSize(),color=StudioBackground) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                StudioBrand(Modifier.weight(1f))
                TextButton(onClick={if(dirty) lockDialog=true else lock()},modifier=Modifier.heightIn(min=48.dp)) { Text("Bloquear") }
            }
            HorizontalDivider(color=StudioLine)
            LazyColumn(
                modifier=Modifier.weight(1f).widthIn(max=760.dp).fillMaxWidth().align(Alignment.CenterHorizontally).testTag("studio-list"),
                state=when(page) { StudioPage.HOME -> homeScroll;StudioPage.WHEEL -> editorScroll;StudioPage.SETTINGS -> settingsScroll;StudioPage.HISTORY -> historyScroll },
                contentPadding=PaddingValues(horizontal=StudioTokens.pagePadding,vertical=16.dp),
                verticalArrangement=Arrangement.spacedBy(StudioTokens.itemGap)
            ) {
                item(key="heading-"+page.name) {
                    Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
                        Text(page.title,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.semantics { heading() })
                        Text(page.subtitle,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                    }
                }
                if(eventClosed && (page==StudioPage.WHEEL || page==StudioPage.SETTINGS)) {
                    item("closed-preview") {
                        StudioCard("Evento cerrado","Configuración conservada para consulta. Para editar, duplica el evento desde Inicio.") {
                            StudioStatus("SOLO LECTURA")
                            Text(settings.wheel.title,style=MaterialTheme.typography.titleLarge)
                            Text(settings.wheel.segments.size.toString()+" casillas · "+settings.wheel.durationSeconds+" s · "+settings.theme.display,color=StudioMuted)
                            WheelArtwork(settings,{0f},{false},Modifier.fillMaxWidth().height(210.dp))
                            OutlinedButton(onClick={navigate(StudioPage.HOME)},modifier=Modifier.fillMaxWidth()) { Text("Volver a mis eventos") }
                        }
                    }
                    if(page==StudioPage.SETTINGS) item("closed-global-settings") {
                        StudioCard("Herramientas del estudio") {
                            OutlinedButton(onClick={backup(false)},enabled=!dirty,modifier=Modifier.fillMaxWidth()) { Text("Exportar configuración") }
                            OutlinedButton(onClick={restoreDialog=true},enabled=!dirty && library.events.size<ShowStore.MAX_EVENTS,modifier=Modifier.fillMaxWidth()) { Text("Importar configuración") }
                            OutlinedButton(onClick={pinDialog=true},modifier=Modifier.fillMaxWidth()) { Text("Cambiar PIN administrativo") }
                            if(backupStatus.isNotBlank()) Text(backupStatus,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                        }
                    }
                } else when(page) {
                    StudioPage.HOME -> {
                        item("new-event-action") {
                            Button(onClick={wizard=true},enabled=!dirty && library.events.size<ShowStore.MAX_EVENTS,
                                modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("new-event")) { Text("+ Crear evento") }
                        }
                        item("hero") {
                            StudioCard {
                                StudioStatus(if(journalStatus.isNotBlank()) "REGISTRO POR REVISAR" else if(eventClosed) "EVENTO CERRADO" else if(dirty) "BORRADOR" else "EVENTO ACTIVO",
                                    warning=eventClosed || dirty || journalStatus.isNotBlank())
                                Text(title.ifBlank { "Sin nombre" },style=MaterialTheme.typography.headlineSmall,maxLines=3,overflow=TextOverflow.Ellipsis)
                                Text(theme.display+" · "+slots.size+" casillas · "+seconds.roundToInt()+" s",color=StudioMuted,style=MaterialTheme.typography.bodyMedium)
                                if(valid) Box(Modifier.fillMaxWidth().background(Brush.radialGradient(listOf(StudioRaised,StudioBackground)),StudioTokens.mediumShape)) {
                                    WheelArtwork(draft(),{0f},{false},Modifier.fillMaxWidth().height(176.dp))
                                }
                                Text("Modalidad: "+(operations?.drawRules?.mode ?: DrawMode.PRIZES).displayName(),style=MaterialTheme.typography.labelLarge,color=StudioGold)
                                if(drawBlock!=null && !eventClosed) Text(drawBlock,color=StudioGold,style=MaterialTheme.typography.bodySmall)
                                else if(!eventClosed && !dirty && journalStatus.isBlank()) Text("Listo para girar",color=StudioTeal,style=MaterialTheme.typography.bodySmall)
                                if(journalStatus.isNotBlank()) Text(journalStatus,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                            }
                        }
                        item("event-flow") {
                            StudioCard("Tu evento, paso a paso","Accede directamente a cada herramienta.") {
                                StudioFlowAction("01","Elegir modalidad","Premios, participantes, números o mixta","flow-mode",managerEnabled) { openSection(OpsTab.MODE) }
                                StudioFlowAction("02","Diseñar casillas","Premios, colores y fotografías","flow-wheel") { navigate(StudioPage.WHEEL) }
                                StudioFlowAction("03","Preparar participantes","Registro gratuito y números asignados","flow-people",managerEnabled) { openSection(OpsTab.PEOPLE) }
                                StudioFlowAction("04","Escenario y presentación","Duración, apariencia y sonido","flow-settings") { navigate(StudioPage.SETTINGS) }
                                StudioFlowAction("05","Ganadores y entregas","Consultar resultados y confirmar entregas","flow-winners",managerEnabled) { openSection(OpsTab.WINNERS) }
                                if(dirty) Text("Guarda los cambios para acceder a la gestión.",color=StudioGold,style=MaterialTheme.typography.bodySmall)
                            }
                        }
                        item("dashboard-metrics") {
                            StudioCard("Actividad de tu estudio","Datos de eventos guardados y del historial disponible") {
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    StudioMetric(library.events.size.toString(),"Eventos",Modifier.weight(1f),"Máximo "+ShowStore.MAX_EVENTS)
                                    StudioMetric(activity.total.toString(),"Rondas del evento",Modifier.weight(1f),"Historial local")
                                }
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    StudioMetric(activity.confirmed.toString(),"Confirmadas",Modifier.weight(1f))
                                    StudioMetric(activity.recovered.toString(),"Recuperadas",Modifier.weight(1f))
                                }
                                Text("Hasta 100 registros en total. No es un contador histórico acumulado.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                            }
                        }
                        item("events") {
                            StudioCard("Mis eventos",library.events.size.toString()+" de "+ShowStore.MAX_EVENTS+" guardados") {
                                StudioChoice("Evento actual",settings,library.events,{it.wheel.title},{ event -> save(EventLibrary(library.events,event.id));status="" },!dirty)
                                OutlinedButton(onClick={
                                    val event=settings.copy(id=UUID.randomUUID().toString(),wheel=settings.wheel.copy(title=settings.wheel.title.take(72)+" (copia)"))
                                    save(EventLibrary(library.events+event,event.id))
                                },enabled=!dirty && library.events.size<ShowStore.MAX_EVENTS,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) { Text("Duplicar evento") }
                                TextButton(onClick={deleteDialog=true},enabled=!dirty && library.events.size>1 && !operationsExist,modifier=Modifier.heightIn(min=48.dp)) {
                                    Text("Eliminar evento",color=if(library.events.size>1 && !dirty) MaterialTheme.colorScheme.error else StudioMuted)
                                }
                                if(operationsExist) Text("El evento tiene registros de gestión y no se puede eliminar.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                if(library.events.size>=ShowStore.MAX_EVENTS) Text("Has alcanzado el límite de 20 eventos.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                if(dirty) Text("Guarda o descarta los cambios antes de cambiar de evento.",style=MaterialTheme.typography.bodySmall,color=StudioGold)
                            }
                        }
                        item("shortcuts") {
                            StudioCard("Herramientas del estudio") {
                                StudioExpandButton("Más herramientas",productionTools,{productionTools=!productionTools},"studio-more-tools")
                                if(productionTools) {
                                    Button(onClick=manage,enabled=managerEnabled,modifier=Modifier.fillMaxWidth().testTag("manage-event")) { Text("Gestionar evento y obsequios") }
                                    OutlinedButton(onClick={openSection(OpsTab.GIFTS)},enabled=managerEnabled,modifier=Modifier.fillMaxWidth()) { Text("Inventario de obsequios") }
                                    OutlinedButton(onClick={openSection(OpsTab.DELIVERIES)},enabled=managerEnabled,modifier=Modifier.fillMaxWidth()) { Text("Registrar entregas") }
                                    OutlinedButton(onClick=remoteClient,enabled=managerEnabled,modifier=Modifier.fillMaxWidth().testTag("open-remote-client")) { Text("Usar como mando remoto") }
                                    OutlinedButton(onClick={secureDialog=false},enabled=managerEnabled && journalStatus.isBlank(),modifier=Modifier.fillMaxWidth().testTag("secure-backup-export")) { Text("Exportar evento cifrado") }
                                    OutlinedButton(onClick={secureDialog=true},enabled=managerEnabled && journalStatus.isBlank(),modifier=Modifier.fillMaxWidth().testTag("secure-backup-import")) { Text("Restaurar evento cifrado") }
                                    if(backupStatus.isNotBlank()) Text(backupStatus,style=MaterialTheme.typography.bodySmall,color=StudioTeal)
                                }
                            }
                        }
                        item("last") {
                            StudioCard("Actividad reciente") {
                                val latest=currentHistory.firstOrNull()
                                if(latest==null) Text("Todavía no hay rondas registradas.",style=MaterialTheme.typography.bodyMedium,color=StudioMuted)
                                else HistoryRow(latest)
                                if(activity.top.isNotEmpty()) {
                                    HorizontalDivider(color=StudioLine)
                                    Text("Resultados confirmados más frecuentes",style=MaterialTheme.typography.titleSmall)
                                    activity.top.forEach { (label,total) ->
                                        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment=Alignment.CenterVertically) {
                                                Text(label,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                                                Text(total.toString(),color=StudioGold)
                                            }
                                            LinearProgressIndicator(progress={total.toFloat()/activity.confirmed},modifier=Modifier.fillMaxWidth().height(6.dp),
                                                color=StudioGold,trackColor=StudioLine)
                                        }
                                    }
                                    Text("Frecuencia observada en el historial disponible, no predicción de resultados.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                }
                            }
                        }
                    }
                    StudioPage.WHEEL -> {
                        item("preview") {
                            StudioCard {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Vista previa",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                                        Text(slots.size.toString()+" / 60 casillas iguales",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                    }
                                    FilledTonalButton(onClick={
                                        val slot=DraftSlot("Casilla "+(slots.size+1),theme.colors[slots.size%theme.colors.size])
                                        slots=slots+slot;query="";editKey=slot.key;notifyDraft()
                                    },enabled=slots.size<60) { Text("+ Añadir") }
                                }
                                if(valid) WheelArtwork(draft(),{0f},{false},Modifier.fillMaxWidth().height(180.dp))
                                StudioExpandButton("Herramientas de edición",advancedEditor || bulkMode,{advancedEditor=!advancedEditor;if(!advancedEditor) {bulkMode=false;selectedKeys=emptySet()}},"editor-tools")
                                if(advancedEditor || bulkMode) {
                                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick={previewDialog=true},enabled=valid,modifier=Modifier.weight(1f)){Text("Ampliar")}
                                    OutlinedButton(onClick={orderDialog=true},modifier=Modifier.weight(1f).testTag("editor-order")){Text("Ordenar")}
                                }
                                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick={bulkMode=!bulkMode;selectedKeys=emptySet()},modifier=Modifier.weight(1f).testTag("bulk-mode")){Text(if(bulkMode) "Salir de selección" else "Selección múltiple")}
                                    OutlinedButton(onClick={layoutDialog=true},modifier=Modifier.weight(1f)){Text("Distribución")}
                                }
                                }
                                OutlinedTextField(query,{query=it.take(40)},modifier=Modifier.fillMaxWidth().testTag("studio-search"),label={Text("Buscar por nombre o número")},singleLine=true,trailingIcon={if(query.isNotEmpty()) TextButton(onClick={query=""}){Text("×")}})
                                Text(filtered.size.toString()+" de "+slots.size+" casillas · "+if(bulkMode) "toca para seleccionar" else "toca para editar",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                if(bulkMode) {
                                    Text(selectedCount.toString()+" seleccionadas (incluye las ocultas por búsqueda)",style=MaterialTheme.typography.labelMedium,color=StudioGold)
                                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick={selectedKeys=selectedKeys+filtered.map { it.value.key }},enabled=filtered.isNotEmpty(),modifier=Modifier.weight(1f).testTag("select-visible")){Text("Visibles")}
                                        TextButton(onClick={selectedKeys=slots.map { it.key }.toSet()},modifier=Modifier.weight(1f)){Text("Todas")}
                                        TextButton(onClick={selectedKeys=emptySet()},modifier=Modifier.weight(1f)){Text("Ninguna")}
                                    }
                                    Button(onClick={bulkDialog=true},enabled=selectedCount>0,modifier=Modifier.fillMaxWidth().testTag("bulk-open")){Text("Editar seleccionadas")}
                                }
                                if(imageStatus.isNotEmpty()) Text(imageStatus,style=MaterialTheme.typography.bodySmall,color=StudioTeal)
                            }
                        }
                        if(filtered.isEmpty()) item("empty-search") {
                            StudioCard { Text("No hay casillas que coincidan con la búsqueda.",color=StudioMuted) }
                        }
                        items(filtered,key={it.value.key}) { (index,slot) ->
                            Surface(
                                onClick={if(bulkMode) toggleSlot(slot.key) else editKey=slot.key},
                                modifier=Modifier.fillMaxWidth().testTag("slot-row-"+index),
                                shape=RoundedCornerShape(14.dp),
                                color=if(bulkMode && slot.key in selectedKeys) StudioRaised else StudioPanel,
                                border=androidx.compose.foundation.BorderStroke(1.dp,if(bulkMode && slot.key in selectedKeys) StudioGold else StudioLine)
                            ) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth().heightIn(min=36.dp),verticalAlignment=Alignment.CenterVertically,
                                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.size(34.dp).background(Color(slot.color),RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center) {
                                            if(slot.imageId!=null) AssetThumbnail(slot.imageId,Modifier.size(28.dp),small=true)
                                            else Text((index+1).toString(),fontSize=12.sp,fontWeight=FontWeight.Bold,color=Color(StudioContrast.ink(slot.color)))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text("Casilla "+(index+1).toString().padStart(2,'0'),style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold)
                                            Text(if(slot.imageId!=null) "Con fotografía" else "Sin fotografía",style=MaterialTheme.typography.labelSmall,color=StudioMuted)
                                        }
                                        if(bulkMode) Checkbox(slot.key in selectedKeys,onCheckedChange=null)
                                        else Text("Editar ›",style=MaterialTheme.typography.labelLarge,color=StudioGold)
                                    }
                                    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(8.dp),color=StudioBackground,
                                        border=androidx.compose.foundation.BorderStroke(1.dp,StudioLine)) {
                                        Column(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                            Text("Premio u opción",style=MaterialTheme.typography.labelSmall,color=StudioMuted)
                                            Text(slot.label,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                        item("maintenance") {
                            StudioCard("Almacenamiento") {
                                Text("Miniaturas privadas de hasta 384 px. Guarda antes de importar una imagen.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                OutlinedButton(onClick={cleanupDialog=true},enabled=!dirty,modifier=Modifier.fillMaxWidth()) { Text("Liberar imágenes sin uso") }
                            }
                        }
                    }
                    StudioPage.SETTINGS -> {
                        item("event-config") {
                            StudioCard("Evento y duración") {
                                OutlinedTextField(title,{title=it.take(80);notifyDraft()},modifier=Modifier.fillMaxWidth(),label={Text("Nombre del evento")},singleLine=true)
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Text("Duración de ronda",Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                                    Text(seconds.roundToInt().toString()+" s",color=StudioGold,fontWeight=FontWeight.Bold)
                                }
                                Slider(seconds,{seconds=it.roundToInt().toFloat();notifyDraft()},valueRange=10f..90f)
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                    Text("10 s",style=MaterialTheme.typography.labelSmall,color=StudioMuted)
                                    Text("90 s",style=MaterialTheme.typography.labelSmall,color=StudioMuted)
                                }
                            }
                        }
                        item("appearance") {
                            StudioCard("Identidad visual") {
                                StudioChoice("Temática",theme,StageTheme.entries.toList(),{it.display},{theme=it;notifyDraft()})
                                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    theme.colors.forEach { color -> Box(Modifier.weight(1f).height(20.dp).background(Color(color),RoundedCornerShape(5.dp))) }
                                }
                                OutlinedButton(onClick={slots=slots.mapIndexed { i,s -> s.copy(color=theme.colors[i%theme.colors.size]) };notifyDraft()},modifier=Modifier.fillMaxWidth()) { Text("Aplicar paleta a casillas") }
                                StudioChoice("Fondo del escenario",backdrop,StageBackground.entries.toList(),{it.display},{backdrop=it;notifyDraft()})
                                StudioExpandButton("Ajustes visuales avanzados",advancedSettings,{advancedSettings=!advancedSettings},"advanced-visual")
                                if(advancedSettings) {
                                StudioChoice("Ángulo de cámara",cameraView,CameraView.entries.toList(),{it.display},{cameraView=it;notifyDraft()})
                                StudioChoice("Acabado",finish,WheelFinish.entries.toList(),{it.display},{finish=it;notifyDraft()})
                                StudioChoice("Calidad gráfica",graphics,GraphicsProfile.entries.toList(),{it.display},{graphics=it;notifyDraft()})
                                Text("Económico reduce la resolución y las caras laterales.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                }
                            }
                        }
                        item("audio") {
                            StudioCard("Audio y efectos") {
                                StudioSwitch("Sonidos del escenario",sound,{sound=it;notifyDraft()})
                                if(sound) {
                                    Text("Volumen de efectos · "+volume+"%",style=MaterialTheme.typography.labelLarge,color=StudioGold)
                                    Slider(volume.toFloat(),{volume=it.roundToInt();notifyDraft()},valueRange=0f..100f)
                                }
                                StudioSwitch("Música ambiental",mix.music,{mix=mix.copy(music=it);notifyDraft()},"Melodía ambiental original, solo durante el giro.")
                                if(mix.music) {
                                    Text("Volumen de música · "+mix.musicVolume+"%",color=StudioGold,style=MaterialTheme.typography.labelLarge)
                                    Slider(mix.musicVolume.toFloat(),{mix=mix.copy(musicVolume=it.roundToInt());notifyDraft()},valueRange=0f..100f)
                                }
                                StudioSwitch("Narración en español",mix.narration,{mix=mix.copy(narration=it);notifyDraft()},"Requiere una voz española local instalada. No se envían nombres, etiquetas ni historial al motor de voz.")
                                if(mix.narration) {
                                    Text("Volumen de voz · "+mix.narrationVolume+"%",color=StudioGold,style=MaterialTheme.typography.labelLarge)
                                    Slider(mix.narrationVolume.toFloat(),{mix=mix.copy(narrationVolume=it.roundToInt());notifyDraft()},valueRange=0f..100f)
                                }
                                HorizontalDivider(color=StudioLine)
                                StudioSwitch("Iluminación y confeti",effects,{effects=it;notifyDraft()})
                                StudioChoice("Presentación del resultado",revealStyle,RevealStyle.entries.toList(),{it.display},{revealStyle=it;notifyDraft()})
                            }
                        }
                        item("display") {
                            StudioCard("Pantallas y accesibilidad") {
                                StudioSwitch("Movimiento reducido",reducedMotion,{reducedMotion=it;notifyDraft()},"Conserva duración y resultado, sin giro continuo ni confeti.")
                                HorizontalDivider(color=StudioLine)
                                StudioSwitch("Pantalla externa",externalDisplay,{externalDisplay=it;notifyDraft()},"Salida de solo lectura en pantallas compatibles con Android.")
                            }
                        }
                        item("security") {
                            StudioCard("Respaldo de eventos") {
                                Text("Archivo JSON de configuraciones. No incluye fotografías, PIN ni historial. Importar añade copias nuevas sin eliminar eventos.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                OutlinedButton(onClick={backup(false)},enabled=!dirty,modifier=Modifier.fillMaxWidth()) { Text("Exportar configuración") }
                                OutlinedButton(onClick={restoreDialog=true},enabled=!dirty && library.events.size<ShowStore.MAX_EVENTS,modifier=Modifier.fillMaxWidth()) { Text("Importar configuración") }
                                if(backupStatus.isNotBlank()) Text(backupStatus,style=MaterialTheme.typography.bodySmall,color=StudioTeal)
                            }
                        }
                        item("security-local") {
                            StudioCard("Seguridad local") {
                                OutlinedButton(onClick={pinDialog=true},modifier=Modifier.fillMaxWidth()) { Text("Cambiar PIN administrativo") }
                                Text("Ruletea.pe · funcionamiento local",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                            }
                        }
                    }
                    StudioPage.HISTORY -> {
                        item("history-filter") {
                            StudioCard {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(visibleHistory.size.toString(),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=StudioGold)
                                        Text("Resultados registrados",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                    }
                                    FilledTonalButton(onClick={export(visibleHistory)},enabled=visibleHistory.isNotEmpty()) { Text("Exportar CSV") }
                                }
                                StudioSwitch("Solo evento actual",onlyCurrent,{onlyCurrent=it})
                                if(exportStatus.isNotEmpty()) Text(exportStatus,style=MaterialTheme.typography.bodySmall,color=StudioTeal)
                                if(journalStatus.isNotBlank()) Text(journalStatus,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                            }
                        }
                        if(visibleHistory.isEmpty()) item("empty-history"){ StudioCard { Text("Los resultados aparecerán aquí después de cada ronda.",color=StudioMuted) } }
                        items(visibleHistory) { entry -> StudioCard { HistoryRow(entry) } }
                        item("history-note") { Text("Se conservan hasta 100 resultados locales. El historial no es inviolable.",style=MaterialTheme.typography.bodySmall,color=StudioMuted) }
                    }
                }
            }
            if(saveStatus.startsWith("No se pudo")) Text(saveStatus,Modifier.fillMaxWidth().padding(horizontal=16.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
            Surface(color=StudioPanel) {
                Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    if(draftStatus.isNotEmpty()) Text(draftStatus,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite },style=MaterialTheme.typography.labelSmall,color=if(draftStatus.startsWith("No se pudo")) MaterialTheme.colorScheme.error else StudioMuted)
                    if(dirty || status.isNotEmpty() || saveStatus.isNotEmpty()) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(if(!valid) "Completa la configuración" else if(dirty) "Cambios sin guardar" else if(saveStatus.isNotEmpty()) saveStatus else status,
                                Modifier.weight(1f),style=MaterialTheme.typography.labelMedium,color=if(!valid) MaterialTheme.colorScheme.error else if(dirty) StudioGold else StudioTeal)
                            if(dirty) TextButton(onClick={discardDialog=true},contentPadding=PaddingValues(horizontal=8.dp,vertical=0.dp)) { Text("Descartar") }
                        }
                    }
                    if(drawBlock!=null && !eventClosed && journalStatus.isBlank()) Text(drawBlock,style=MaterialTheme.typography.bodySmall,color=StudioGold,modifier=Modifier.testTag("studio-draw-block"))
                    val saveAction: @Composable (Modifier)->Unit = { modifier ->
                        OutlinedButton(onClick={save(persist())},enabled=valid && dirty && !eventClosed,modifier=modifier.heightIn(min=48.dp).testTag("studio-save"),
                            shape=StudioTokens.mediumShape,contentPadding=PaddingValues(horizontal=10.dp,vertical=8.dp)) { Text("Guardar") }
                    }
                    val launchAction: @Composable (Modifier)->Unit = { modifier ->
                        Button(onClick={open(persist())},enabled=valid && journalStatus.isBlank() && !eventClosed && !saveBusy && drawBlock==null,modifier=modifier.heightIn(min=48.dp).testTag("studio-launch"),
                            shape=StudioTokens.mediumShape,contentPadding=PaddingValues(horizontal=10.dp,vertical=8.dp)) { Text(if(eventClosed) "Evento cerrado" else "Abrir ruleta") }
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        if(maxWidth<300.dp || LocalDensity.current.fontScale>=1.4f) {
                            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                launchAction(Modifier.fillMaxWidth())
                                if(dirty) saveAction(Modifier.fillMaxWidth())
                            }
                        } else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            if(dirty) saveAction(Modifier.weight(1f))
                            launchAction(Modifier.weight(1.5f))
                        }
                    }
                }
            }
            NavigationBar(containerColor=StudioPanel,windowInsets=WindowInsets(0,0,0,0),modifier=Modifier.heightIn(min=64.dp)) {
                StudioPage.entries.forEach { item ->
                    NavigationBarItem(selected=page==item,onClick={navigate(item)},icon={StudioGlyph(item,if(page==item) StudioGold else StudioMuted)},
                        label={Text(item.label,style=MaterialTheme.typography.labelSmall,maxLines=2,textAlign=androidx.compose.ui.text.style.TextAlign.Center)},alwaysShowLabel=true,
                        colors=NavigationBarItemDefaults.colors(selectedIconColor=StudioGold,selectedTextColor=StudioGold,indicatorColor=Color(0xFF403322),unselectedIconColor=StudioMuted,unselectedTextColor=StudioMuted))
                }
            }
        }
    }
    if(previewDialog && valid) WheelPreviewDialog(draft()){previewDialog=false}
    if(orderDialog) SlotOrderDialog(slots,{orderDialog=false}) { reordered ->
        orderDialog=false;slots=reordered;notifyDraft()
    }
    if(bulkDialog && selectedCount>0) BulkSlotDialog(selectedCount,theme,{bulkDialog=false}) { patch ->
        slots=slots.map { slot ->
            if(slot.key !in selectedKeys) slot else patch.apply(Segment(slot.label,slot.color,slot.imageId)).let { updated ->
                slot.copy(label=updated.label,color=updated.color,imageId=updated.imageId)
            }
        }
        bulkDialog=false;bulkMode=false;selectedKeys=emptySet();notifyDraft()
    }
    if(layoutDialog) AlertDialog(onDismissRequest={layoutDialog=false},title={Text("Distribución de casillas")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Estas acciones conservan todas las casillas y sus imágenes; solo modifican el orden o los colores.")
            OutlinedButton(onClick={slots=WheelEditing.spread(slots){it.label};layoutDialog=false;notifyDraft()},modifier=Modifier.fillMaxWidth()){Text("Separar etiquetas repetidas")}
            OutlinedButton(onClick={slots=slots.mapIndexed { i,slot -> slot.copy(color=theme.colors[i%theme.colors.size]) };layoutDialog=false;notifyDraft()},modifier=Modifier.fillMaxWidth()){Text("Aplicar paleta del tema")}
        }
    },confirmButton={TextButton(onClick={layoutDialog=false}){Text("Cerrar")}})
    if(wizard) EventWizard({wizard=false}) { event ->
        wizard=false
        if(!dirty && !saveBusy && library.events.size<ShowStore.MAX_EVENTS) {
            save(EventLibrary(library.events+event,event.id));navigate(StudioPage.WHEEL)
        }
    }
    if(saveBusy) AlertDialog(onDismissRequest={},properties=androidx.compose.ui.window.DialogProperties(dismissOnBackPress=false,dismissOnClickOutside=false),title={Text("Guardando configuración")},text={Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){CircularProgressIndicator(Modifier.size(28.dp));Text("Confirmando almacenamiento local…")}},confirmButton={})
    if(discardDialog) ConfirmStudio("Descartar cambios","Se restaurará la última configuración guardada.","Descartar",{discardDialog=false},{reset();discardDialog=false})
    if(lockDialog) ConfirmStudio("Bloquear administrador","Los cambios se conservan como borrador local si su guardado se confirma.","Bloquear",{lockDialog=false},{lockDialog=false;lock()})
    if(cleanupDialog) ConfirmStudio("Liberar espacio","Solo se eliminarán miniaturas internas sin referencias. Las fotografías originales no se modifican.","Liberar",{cleanupDialog=false},{cleanupDialog=false;cleanupImages()})
    secureDialog?.let { restore -> SecureBackupDialog(restore,{secureDialog=null}) { password -> secureDialog=null;secureBackup(restore,password) } }
    if(restoreDialog) ConfirmStudio("Importar eventos","Se añadirán copias de las configuraciones sin fotografías. No se modificará el historial ni el PIN. El límite total es de 20 eventos.","Importar",{restoreDialog=false},{restoreDialog=false;backup(true)})
    if(deleteDialog) ConfirmStudio("Eliminar evento","Se eliminará la configuración del evento. El historial se conservará.","Eliminar",{deleteDialog=false},{
        val remaining=library.events.filter { it.id!=settings.id }
        if(remaining.isNotEmpty()) save(EventLibrary(remaining,remaining.first().id))
        deleteDialog=false
    })
    if(pinDialog) ChangePinDialog(pins){pinDialog=false}
    val editIndex=slots.indexOfFirst { it.key==editKey }
    if(editIndex>=0) {
        val original=slots[editIndex]
        SlotDialog(original,theme,editIndex,slots.size,!dirty,{editKey=null},{ changed ->
            slots=slots.map { if(it.key==original.key) changed else it };editKey=null;notifyDraft()
        },{editKey=null;pickImage(editIndex)},{
            slots=slots.filterNot { it.key==original.key };selectedKeys=selectedKeys-original.key;editKey=null;notifyDraft()
        },{ direction ->
            val target=editIndex+direction
            if(target in slots.indices) {
                slots=WheelEditing.move(slots,editIndex,target);editKey=null;notifyDraft()
            }
        })
    }
}

@Composable
private fun StudioShortcut(page:StudioPage,description:String,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=click).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).background(StudioRaised,RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center){StudioGlyph(page,StudioGold)}
        Column(Modifier.weight(1f)) {
            Text(page.title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
            Text(description,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
        }
        Text("›",fontSize=24.sp,color=StudioGold)
    }
}

@Composable
internal fun <T> StudioChoice(label:String,selected:T,options:List<T>,display:(T)->String,change:(T)->Unit,enabled:Boolean=true) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(label,style=MaterialTheme.typography.labelMedium,color=StudioMuted)
        Box {
            OutlinedButton(onClick={expanded=true},enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),shape=StudioTokens.mediumShape,
                contentPadding=PaddingValues(horizontal=12.dp,vertical=10.dp)) {
                Text(display(selected),Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis,color=if(enabled) StudioText else StudioMuted)
                Text("⌄",color=StudioGold,fontSize=19.sp)
            }
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                options.forEach { value ->
                    DropdownMenuItem(text={Text(display(value),color=if(value==selected) StudioGold else StudioText)},onClick={expanded=false;change(value)})
                }
            }
        }
    }
}

@Composable
private fun StudioSwitch(label:String,checked:Boolean,change:(Boolean)->Unit,description:String?=null) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(value=checked,role=Role.Switch,onValueChange=change),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Medium)
            if(description!=null) Text(description,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
        }
        Switch(checked,onCheckedChange=null)
    }
}

@Composable
private fun HistoryRow(entry:ResultEntry) {
    val recovered=entry.status==RoundStatus.RECOVERED
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(38.dp).background(StudioRaised,RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center){StudioGlyph(StudioPage.HISTORY,StudioGold)}
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(entry.label,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            Text(entry.event,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            Text(DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(entry.time)),style=MaterialTheme.typography.labelSmall,color=StudioMuted)
            Text(if(recovered) "Recuperado tras interrupción" else "Registrado",style=MaterialTheme.typography.labelSmall,color=if(recovered) StudioGold else StudioTeal)
        }
    }
}

@Composable
private fun ConfirmStudio(title:String,message:String,action:String,close:()->Unit,confirm:()->Unit) {
    AlertDialog(onDismissRequest=close,title={Text(title)},text={Text(message)},confirmButton={TextButton(onClick=confirm){Text(action)}},dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
private fun SlotDialog(slot:DraftSlot,theme:StageTheme,index:Int,count:Int,canImport:Boolean,close:()->Unit,save:(DraftSlot)->Unit,importImage:()->Unit,remove:()->Unit,move:(Int)->Unit) {
    var label by remember(slot.key){mutableStateOf(slot.label)}
    var hex by remember(slot.key){mutableStateOf(WheelEditing.rgbHex(slot.color))}
    val parsedColor=WheelEditing.parseRgb(hex)
    val color=parsedColor ?: slot.color
    var image by remember(slot.key){mutableStateOf(slot.imageId)}
    var deleting by remember { mutableStateOf(false) }
    val modified=label!=slot.label || parsedColor!=slot.color || image!=slot.imageId
    val palette=(listOf(slot.color)+theme.colors+listOf(0xFFB93838L,0xFF267B56L,0xFF2568A7L,0xFFC28D27L,0xFF713E96L,0xFF40444BL)).distinct()
    AlertDialog(onDismissRequest=close,title={Text(if(deleting) "Eliminar casilla" else "Casilla "+(index+1))},text={
        if(deleting) Text("Se quitará la casilla de la configuración. Guarda para aplicar el cambio.")
        else Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(label,{label=it.take(40)},label={Text("Premio u opción")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text("Color",style=MaterialTheme.typography.labelLarge)
            StudioColorEditor(hex,{hex=it},palette)
            HorizontalDivider(color=StudioLine)
            if(image!=null) AssetThumbnail(image,Modifier.fillMaxWidth().height(72.dp))
            OutlinedButton(onClick=importImage,enabled=canImport && !modified,modifier=Modifier.fillMaxWidth()){Text(if(image==null) "Añadir imagen" else "Cambiar imagen")}
            if(image!=null) TextButton(onClick={image=null}){Text("Quitar imagen")}
            if(!canImport || modified) Text("Guarda los cambios antes de importar imágenes.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick={move(-1)},enabled=index>0 && !modified,modifier=Modifier.weight(1f)){Text("↑ Subir")}
                OutlinedButton(onClick={move(1)},enabled=index<count-1 && !modified,modifier=Modifier.weight(1f)){Text("↓ Bajar")}
            }
            TextButton(onClick={deleting=true},enabled=count>2){Text("Eliminar casilla",color=MaterialTheme.colorScheme.error)}
        }
    },confirmButton={
        if(deleting) TextButton(onClick=remove){Text("Eliminar",color=MaterialTheme.colorScheme.error)}
        else TextButton(onClick={save(slot.copy(label=label.trim(),color=color,imageId=image))},enabled=label.isNotBlank() && parsedColor!=null){Text("Aplicar")}
    },dismissButton={TextButton(onClick={if(deleting) deleting=false else close()}){Text("Cancelar")}})
}
