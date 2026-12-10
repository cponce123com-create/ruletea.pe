package pe.ruletea.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.Segment
import pe.ruletea.engine.RoundStatus
import pe.ruletea.engine.WheelConfig
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlin.math.roundToInt

private data class DraftSlot(val label: String, val color: Long, val key: String=UUID.randomUUID().toString(), val imageId: String?=null)

@Composable
internal fun AdminScreen(library: EventLibrary, history: List<ResultEntry>, pins: PinStore, save: (EventLibrary)->Unit, open: ()->Unit, lock: ()->Unit, export: (List<ResultEntry>)->Unit, exportStatus: String, pickImage: (Int)->Unit, imageStatus: String, cleanupImages: ()->Unit, journalStatus: String) {
    val settings=library.active
    var title by remember(settings.id) { mutableStateOf(settings.wheel.title) }
    var seconds by remember(settings.id) { mutableFloatStateOf(settings.wheel.durationSeconds.toFloat()) }
    var slots by remember(settings.id,settings.wheel.segments) { mutableStateOf(settings.wheel.segments.map { DraftSlot(it.label,it.color,imageId=it.imageId) }) }
    var theme by remember(settings.id) { mutableStateOf(settings.theme) }
    var sound by remember(settings.id) { mutableStateOf(settings.sound) }
    var effects by remember(settings.id) { mutableStateOf(settings.effects) }
    var revealStyle by remember(settings.id) { mutableStateOf(settings.revealStyle) }
    var reducedMotion by remember(settings.id) { mutableStateOf(settings.reducedMotion) }
    var volume by remember(settings.id) { mutableIntStateOf(settings.volume) }
    var externalDisplay by remember(settings.id) { mutableStateOf(settings.externalDisplay) }
    var cameraView by remember(settings.id) { mutableStateOf(settings.cameraView) }
    var graphics by remember(settings.id) { mutableStateOf(settings.graphics) }
    var finish by remember(settings.id) { mutableStateOf(settings.finish) }
    var eventMenu by remember { mutableStateOf(false) }
    var cleanupDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf(false) }
    var editIndex by remember { mutableIntStateOf(-1) }
    var status by remember { mutableStateOf("") }
    var onlyCurrent by remember { mutableStateOf(true) }
    val visibleHistory=if(onlyCurrent) history.filter { it.eventId==settings.id } else history
    val valid=title.isNotBlank() && title.trim().length<=80 && slots.size in 2..60 && slots.all { it.label.isNotBlank() && it.label.trim().length<=40 }
    fun draft(): ShowSettings=ShowSettings(WheelConfig(title.trim(),slots.map { Segment(it.label.trim(),it.color,it.imageId) },seconds.roundToInt()),theme,sound,effects,settings.id,revealStyle,reducedMotion,volume,externalDisplay,cameraView,graphics,finish)
    val dirty=valid && draft()!=settings || !valid
    fun persist(next: ShowSettings=draft()): EventLibrary=EventLibrary(library.events.map { if(it.id==settings.id) next else it },settings.id)
    fun select(id: String) { save(EventLibrary(library.events,id));status="" }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("RULETEA.PE",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary)
                    Text("Estudio de eventos gratuitos")
                }
                TextButton(onClick=lock) { Text("Bloquear") }
            }
            Card {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("01 · Mis eventos",style=MaterialTheme.typography.titleLarge)
                    Box {
                        OutlinedButton(onClick={eventMenu=true},enabled=!dirty) { Text(settings.wheel.title+" ▾") }
                        DropdownMenu(expanded=eventMenu,onDismissRequest={eventMenu=false}) {
                            library.events.forEach { event -> DropdownMenuItem(text={Text(event.wheel.title)},onClick={eventMenu=false;select(event.id)}) }
                        }
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick={
                            val event=ShowStore.newEvent()
                            save(EventLibrary(library.events+event,event.id))
                        },enabled=!dirty && library.events.size<ShowStore.MAX_EVENTS) { Text("Nuevo") }
                        OutlinedButton(onClick={
                            val duplicate=settings.copy(id=UUID.randomUUID().toString(),wheel=settings.wheel.copy(title=(settings.wheel.title.take(72)+" (copia)")))
                            save(EventLibrary(library.events+duplicate,duplicate.id))
                        },enabled=!dirty && library.events.size<ShowStore.MAX_EVENTS) { Text("Duplicar") }
                    }
                    TextButton(onClick={deleteDialog=true},enabled=!dirty && library.events.size>1) { Text("Eliminar evento",color=MaterialTheme.colorScheme.error) }
                    if(dirty) Text("Guarda o descarta los cambios antes de cambiar de evento.",style=MaterialTheme.typography.bodySmall)
                    Text(library.events.size.toString()+" / "+ShowStore.MAX_EVENTS+" eventos locales",style=MaterialTheme.typography.bodySmall)
                }
            }
            Card {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("02 · Configuración",style=MaterialTheme.typography.titleLarge)
                    OutlinedTextField(title,{title=it.take(80);status=""},label={Text("Nombre")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                    Text("Duración: "+seconds.roundToInt()+" segundos")
                    Slider(seconds,{seconds=it;status=""},valueRange=10f..90f,steps=79)
                    Text("Tema visual")
                    StageTheme.entries.forEach { item ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=theme==item,onClick={theme=item;status=""})
                            Text(item.display)
                        }
                    }
                    OutlinedButton(onClick={slots=slots.mapIndexed { i,s -> s.copy(color=theme.colors[i%theme.colors.size]) };status=""}) { Text("Aplicar paleta del tema a casillas") }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Sonido",Modifier.weight(1f)); Switch(sound,{sound=it;status=""})
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Efectos",Modifier.weight(1f)); Switch(effects,{effects=it;status=""})
                    }
                    if(sound) {
                        Text("Volumen: "+volume+"%")
                        Slider(volume.toFloat(),{ volume=it.roundToInt();status="" },valueRange=0f..100f)
                    }
                    Text("Geometría y acabado de la rueda",style=MaterialTheme.typography.titleMedium)
                    CameraView.entries.forEach { view ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=cameraView==view,onClick={cameraView=view;status=""})
                            Text(view.display)
                        }
                    }
                    WheelFinish.entries.forEach { material ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=finish==material,onClick={finish=material;status=""})
                            Text(material.display)
                        }
                    }
                    Text("Calidad gráfica",style=MaterialTheme.typography.titleMedium)
                    GraphicsProfile.entries.forEach { profile ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=graphics==profile,onClick={graphics=profile;status=""})
                            Text(profile.display)
                        }
                    }
                    Text("El perfil económico reduce la resolución del disco y su geometría lateral.",style=MaterialTheme.typography.bodySmall)
                    Text("Presentación del resultado",style=MaterialTheme.typography.titleMedium)
                    RevealStyle.entries.forEach { style ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=revealStyle==style,onClick={revealStyle=style;status=""})
                            Text(style.display)
                        }
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Movimiento reducido")
                            Text("Sin giro continuo ni confeti; conserva la misma duración y resultado.",style=MaterialTheme.typography.bodySmall)
                        }
                        Switch(reducedMotion,{reducedMotion=it;status=""})
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Pantalla externa")
                            Text("Presentación de solo lectura en pantallas compatibles con Android.",style=MaterialTheme.typography.bodySmall)
                        }
                        Switch(externalDisplay,{externalDisplay=it;status=""})
                    }
                }
            }
            Card {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("03 · Editor de casillas",style=MaterialTheme.typography.titleLarge)
                    Text(slots.size.toString()+" / 60 · Casillas del mismo tamaño")
                    Text("Guarda los cambios antes de importar imágenes. Se guardan miniaturas locales de hasta 384 px.",style=MaterialTheme.typography.bodySmall)
                    if(imageStatus.isNotEmpty()) Text(imageStatus)
                    OutlinedButton(onClick={cleanupDialog=true},enabled=!dirty) { Text("Liberar espacio de imágenes") }
                    Text("Solo elimina copias internas sin referencias en eventos guardados.",style=MaterialTheme.typography.bodySmall)
                    if(valid) WheelArtwork(draft(),{0f},{false},Modifier.fillMaxWidth().height(220.dp))
                    slots.forEachIndexed { i,slot ->
                        key(slot.key) {
                            Column {
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.size(20.dp).background(Color(slot.color),CircleShape))
                                if(slot.imageId!=null) AssetThumbnail(slot.imageId,Modifier.size(36.dp),small=true)
                                Spacer(Modifier.width(8.dp))
                                Text((i+1).toString()+". "+slot.label,Modifier.weight(1f),maxLines=2)
                                TextButton(onClick={editIndex=i}) { Text("Editar") }
                                TextButton(onClick={slots=slots.filterIndexed { j,_->j!=i };status=""},enabled=slots.size>2) { Text("−") }
                            }
                            Row {
                                TextButton(onClick={pickImage(i)},enabled=!dirty) { Text(if(slot.imageId==null) "+ Imagen" else "Cambiar imagen") }
                                if(slot.imageId!=null) TextButton(onClick={slots=slots.mapIndexed { j,s -> if(j==i) s.copy(imageId=null) else s };status=""}) { Text("Quitar imagen") }
                            }
                            }
                        }
                    }
                    OutlinedButton(onClick={slots=slots+DraftSlot("Casilla "+(slots.size+1),theme.colors[slots.size%theme.colors.size]);status=""},enabled=slots.size<60) { Text("+ Agregar casilla") }
                }
            }
            if(!valid) Text("Completa el nombre y las casillas.",color=MaterialTheme.colorScheme.error)
            Button(onClick={save(persist());status="Configuración guardada"},enabled=valid,modifier=Modifier.fillMaxWidth()) { Text("Guardar configuración") }
            OutlinedButton(onClick={
                title=settings.wheel.title;seconds=settings.wheel.durationSeconds.toFloat();slots=settings.wheel.segments.map { DraftSlot(it.label,it.color,imageId=it.imageId) };theme=settings.theme;sound=settings.sound;effects=settings.effects;revealStyle=settings.revealStyle;reducedMotion=settings.reducedMotion;volume=settings.volume;externalDisplay=settings.externalDisplay;cameraView=settings.cameraView;graphics=settings.graphics;finish=settings.finish;status=""
            },enabled=dirty,modifier=Modifier.fillMaxWidth()) { Text("Descartar cambios") }
            Button(onClick={save(persist());open()},enabled=valid,modifier=Modifier.fillMaxWidth()) { Text("Abrir escenario a pantalla completa") }
            if(status.isNotEmpty()) Text(status)
            Card {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("04 · Historial",style=MaterialTheme.typography.titleLarge)
                    if(journalStatus.isNotBlank()) Text(journalStatus,color=MaterialTheme.colorScheme.error)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Solo este evento",Modifier.weight(1f));Switch(onlyCurrent,{onlyCurrent=it})
                    }
                    Text(visibleHistory.size.toString()+" resultados")
                    visibleHistory.take(12).forEach {
                        Text(it.label,style=MaterialTheme.typography.titleMedium)
                        Text(it.event+" · "+DateFormat.getDateTimeInstance().format(Date(it.time)),style=MaterialTheme.typography.bodySmall)
                        if(it.status==RoundStatus.RECOVERED) Text("Recuperado después de interrupción; no se volvió a sortear.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                        HorizontalDivider()
                    }
                    OutlinedButton(onClick={export(visibleHistory)},enabled=visibleHistory.isNotEmpty()) { Text("Exportar historial CSV") }
                    if(exportStatus.isNotEmpty()) Text(exportStatus)
                    Text("Hasta 100 resultados locales en total. El historial no es inviolable.",style=MaterialTheme.typography.bodySmall)
                }
            }
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text("05 · Seguridad",style=MaterialTheme.typography.titleLarge)
                    TextButton(onClick={pinDialog=true}) { Text("Cambiar PIN") }
                }
            }
        }
    }
    if(cleanupDialog) AlertDialog(onDismissRequest={cleanupDialog=false},title={Text("Liberar espacio")},text={Text("Se eliminarán únicamente las miniaturas locales que no estén vinculadas a ningún evento guardado. Tus fotografías originales no se modificarán.")},confirmButton={TextButton(onClick={cleanupDialog=false;cleanupImages()}){Text("Liberar")}},dismissButton={TextButton(onClick={cleanupDialog=false}){Text("Cancelar")}})
    if(deleteDialog) AlertDialog(onDismissRequest={deleteDialog=false},title={Text("Eliminar evento")},text={Text("Se eliminará su configuración. El historial se conservará.")},
        confirmButton={TextButton(onClick={
            val remaining=library.events.filter { it.id!=settings.id }
            if(remaining.isNotEmpty()) save(EventLibrary(remaining,remaining.first().id))
            deleteDialog=false
        }){Text("Eliminar")}},dismissButton={TextButton(onClick={deleteDialog=false}){Text("Cancelar")}})
    if(pinDialog) ChangePinDialog(pins){pinDialog=false}
    if(editIndex in slots.indices) {
        val original=slots[editIndex]
        SlotDialog(original,theme,{editIndex=-1}) { changed ->
            val index=editIndex
            slots=slots.mapIndexed { i,s -> if(i==index) changed else s }
            editIndex=-1;status=""
        }
    }
}

@Composable
private fun SlotDialog(slot: DraftSlot, theme: StageTheme, close: ()->Unit, save: (DraftSlot)->Unit) {
    var label by remember(slot.key) { mutableStateOf(slot.label) }
    var color by remember(slot.key) { mutableLongStateOf(slot.color) }
    val palette=(listOf(slot.color)+theme.colors+listOf(0xFFB93838L,0xFF267B56L,0xFF2568A7L,0xFFC28D27L,0xFF713E96L,0xFF40444BL)).distinct()
    AlertDialog(onDismissRequest=close,title={Text("Editar casilla")},text={
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(label,{label=it.take(40)},label={Text("Texto")},singleLine=true)
            palette.chunked(6).forEach { group ->
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    group.forEach { option ->
                        Box(Modifier.size(28.dp).background(Color(option),CircleShape)
                            .border(if(option==color) 3.dp else 1.dp,Color.White,CircleShape)
                            .semantics { contentDescription="Color "+option.toString(16) }.clickable { color=option })
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick={save(slot.copy(label=label.trim(),color=color))},enabled=label.isNotBlank()){Text("Guardar")}},
    dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}
