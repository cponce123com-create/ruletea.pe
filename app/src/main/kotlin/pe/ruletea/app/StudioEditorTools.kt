package pe.ruletea.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import pe.ruletea.engine.SegmentEdit
import pe.ruletea.engine.WheelEditing
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun StudioColorEditor(hex: String,change: (String)->Unit,palette: List<Long>,tag: String="editor-hex") {
    val color=WheelEditing.parseRgb(hex)
    val keyboard=LocalSoftwareKeyboardController.current
    var rgb by remember { mutableStateOf(false) }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(48.dp).background(Color(color ?: 0xFF40444B),StudioTokens.mediumShape)
                .border(1.dp,StudioControlOutline,StudioTokens.mediumShape),contentAlignment=Alignment.Center) {
                if(color!=null) Text("Aa",color=Color(StudioContrast.ink(color)),fontWeight=FontWeight.Bold)
            }
            OutlinedTextField(hex,{change(it.take(12))},modifier=Modifier.weight(1f).testTag(tag),
                label={Text("Color HEX")},singleLine=true,isError=color==null,
                keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={keyboard?.hide()}),
                supportingText={Text(if(color==null) "Usa 6 dígitos RGB" else "RGB opaco")})
        }
        Column(Modifier.selectableGroup(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            palette.distinct().chunked(3).forEach { group ->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    group.forEach { option ->
                        val active=option==color
                        Box(Modifier.size(48.dp).background(Color(option),CircleShape)
                            .border(if(active) 3.dp else 1.dp,if(active) StudioGold else StudioControlOutline,CircleShape)
                            .semantics { contentDescription="Color "+WheelEditing.rgbHex(option) }
                            .selectable(active,role=Role.RadioButton,onClick={change(WheelEditing.rgbHex(option))}),
                            contentAlignment=Alignment.Center) {
                            if(active) Text("✓",color=Color(StudioContrast.ink(option)),fontWeight=FontWeight.Bold)
                        }
                    }
                }
            }
        }
        TextButton(onClick={rgb=!rgb}) { Text(if(rgb) "Ocultar ajuste RGB" else "Ajuste RGB") }
        if(rgb) {
            val value=color ?: 0xFF000000L
            listOf("Rojo" to 16,"Verde" to 8,"Azul" to 0).forEach { (name,shift) ->
                val channel=((value shr shift) and 255L).toInt()
                Text(name+" · "+channel,style=MaterialTheme.typography.bodySmall)
                Slider(channel.toFloat(),{ next ->
                    val updated=(value and (255L shl shift).inv()) or (next.roundToInt().coerceIn(0,255).toLong() shl shift)
                    change(WheelEditing.rgbHex(updated))
                },valueRange=0f..255f,modifier=Modifier.semantics { contentDescription=name })
            }
        }
    }
}

@Composable
internal fun BulkSlotDialog(count: Int,theme: StageTheme,close: ()->Unit,apply: (SegmentEdit)->Unit) {
    var rename by remember { mutableStateOf(false) }
    var recolor by remember { mutableStateOf(false) }
    var removeImages by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var hex by remember { mutableStateOf(WheelEditing.rgbHex(theme.colors.first())) }
    val valid=(!rename || label.isNotBlank()) && (!recolor || WheelEditing.parseRgb(hex)!=null) && (rename || recolor || removeImages)
    AlertDialog(onDismissRequest=close,title={Text("Editar "+count+" casillas")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Solo se modifican las propiedades activadas. Los demás datos se conservan.",color=StudioMuted)
            Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(rename,{rename=it},modifier=Modifier.testTag("bulk-rename"));Text("Cambiar etiqueta") }
            if(rename) OutlinedTextField(label,{label=it.take(40)},label={Text("Nueva etiqueta")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("bulk-label"))
            Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(recolor,{recolor=it},modifier=Modifier.testTag("bulk-recolor"));Text("Cambiar color") }
            if(recolor) StudioColorEditor(hex,{hex=it},theme.colors,"bulk-hex")
            Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(removeImages,{removeImages=it});Text("Quitar imágenes de las casillas") }
            if(removeImages) Text("No elimina los archivos originales.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
        }
    },confirmButton={TextButton(onClick={apply(SegmentEdit(if(rename) label.trim() else null,if(recolor) WheelEditing.parseRgb(hex) else null,removeImages))},
        enabled=valid,modifier=Modifier.testTag("bulk-apply")){Text("Aplicar")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

/** A staged order editor. Long-press drag works within visible rows; numeric positioning
 * and arrow controls also support long lists and accessible non-gesture operation.
 */
@Composable
internal fun SlotOrderDialog(slots: List<DraftSlot>,close: ()->Unit,apply: (List<DraftSlot>)->Unit) {
    var working by remember { mutableStateOf(slots.toList()) }
    var chosen by remember { mutableStateOf(slots.first().key) }
    var position by remember { mutableStateOf("1") }
    var dragSource by remember { mutableStateOf<String?>(null) }
    var dragTarget by remember { mutableIntStateOf(-1) }
    val list=rememberLazyListState()
    val keyboard=LocalSoftwareKeyboardController.current
    val selected=working.indexOfFirst { it.key==chosen }
    fun move(from: Int,to: Int) {
        if(from in working.indices && to in working.indices) {
            working=WheelEditing.move(working,from,to)
            position=(working.indexOfFirst { it.key==chosen }+1).toString()
        }
    }
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.padding(16.dp).widthIn(max=580.dp).fillMaxWidth(),shape=StudioTokens.largeShape,color=StudioPanel) {
            Column(Modifier.heightIn(max=650.dp).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Ordenar casillas",style=MaterialTheme.typography.titleLarge)
                Text("Mantén pulsado el asa y arrastra entre filas visibles. Para saltos largos, selecciona una fila y escribe su destino.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                LazyColumn(Modifier.weight(1f,fill=false).heightIn(min=120.dp,max=330.dp).testTag("order-list"),
                    state=list,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(working,key={_,slot->slot.key}) { index,slot ->
                        Surface(shape=StudioTokens.mediumShape,color=if(dragTarget==index) Color(0xFF4B3921) else if(slot.key==chosen) StudioRaised else StudioBackground,
                            border=androidx.compose.foundation.BorderStroke(1.dp,if(dragTarget==index || slot.key==chosen) StudioGold else StudioLine)) {
                            Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
                                Row(Modifier.weight(1f).clickable { chosen=slot.key;position=(index+1).toString() }.padding(8.dp),
                                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Text((index+1).toString(),color=StudioGold,style=MaterialTheme.typography.labelLarge)
                                    Box(Modifier.size(16.dp).background(Color(slot.color),CircleShape))
                                    Text(slot.label,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                                }
                                Box(Modifier.size(48.dp).testTag("drag-handle-"+index)
                                    .semantics { contentDescription="Arrastrar casilla "+(index+1) }
                                    .pointerInput(slot.key) {
                                        var y=0f
                                        detectDragGesturesAfterLongPress(
                                            onDragStart={
                                                val info=list.layoutInfo.visibleItemsInfo.firstOrNull { it.key==slot.key }
                                                if(info!=null) {
                                                    chosen=slot.key;dragSource=slot.key;dragTarget=info.index
                                                    y=info.offset+info.size/2f
                                                }
                                            },
                                            onDragCancel={dragSource=null;dragTarget=-1},
                                            onDragEnd={
                                                val from=working.indexOfFirst { it.key==dragSource }
                                                val target=dragTarget
                                                dragSource=null;dragTarget=-1
                                                move(from,target)
                                            },
                                            onDrag={change,amount->
                                                change.consume()
                                                if(dragSource==slot.key) {
                                                    y+=amount.y
                                                    dragTarget=list.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset+it.size/2f-y) }?.index ?: dragTarget
                                                }
                                            })
                                    },contentAlignment=Alignment.Center) {
                                    Text("☰",style=MaterialTheme.typography.titleLarge,color=StudioGold)
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={move(selected,selected-1)},enabled=selected>0,modifier=Modifier.weight(1f)){Text("↑ Subir")}
                    OutlinedButton(onClick={move(selected,selected+1)},enabled=selected in 0 until working.lastIndex,modifier=Modifier.weight(1f)){Text("↓ Bajar")}
                }
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(position,{position=it.filter(Char::isDigit).take(2)},label={Text("Destino")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number,imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={keyboard?.hide()}),
                        modifier=Modifier.weight(1f).testTag("order-destination"))
                    val destination=position.toIntOrNull()
                    Button(onClick={keyboard?.hide();move(selected,checkNotNull(destination)-1)},enabled=destination!=null && destination in 1..working.size && selected>=0,
                        modifier=Modifier.heightIn(min=48.dp).testTag("order-move")){Text("Mover")}
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick=close,modifier=Modifier.weight(1f)){Text("Cancelar")}
                    Button(onClick={keyboard?.hide();apply(working)},modifier=Modifier.weight(1f).testTag("order-apply")){Text("Aplicar orden")}
                }
            }
        }
    }
}

@Composable
internal fun WheelPreviewDialog(settings: ShowSettings,close: ()->Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var angle by remember { mutableFloatStateOf(0f) }
    AlertDialog(onDismissRequest=close,title={Text("Vista previa interactiva")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(230.dp).clipToBounds().background(StudioBackground,StudioTokens.mediumShape)
                .pointerInput(Unit) {
                    detectTransformGestures { _,pan,scale,rotation ->
                        zoom=(zoom*scale).coerceIn(1f,2.5f)
                        angle=((angle+rotation+pan.x*0.35f)%360f+360f)%360f
                    }
                },contentAlignment=Alignment.Center) {
                WheelArtwork(settings,{angle},{false},Modifier.fillMaxSize().graphicsLayer { scaleX=zoom;scaleY=zoom })
            }
            WheelLegendButton(settings.wheel)
            Text("Zoom: "+(zoom*100).roundToInt()+"%",style=MaterialTheme.typography.labelLarge)
            Slider(zoom,{zoom=it},valueRange=1f..2.5f,modifier=Modifier.testTag("preview-zoom").semantics { contentDescription="Ampliación de la vista previa" })
            Text("Rotación manual: "+angle.roundToInt()+"°",style=MaterialTheme.typography.labelLarge)
            Slider(angle,{angle=it},valueRange=0f..360f,modifier=Modifier.semantics { contentDescription="Rotación manual de la vista previa" })
            Text("Pellizca o arrastra para inspeccionar. No se registra ninguna ronda.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            TextButton(onClick={zoom=1f;angle=0f}){Text("Restablecer vista")}
        }
    },confirmButton={TextButton(onClick=close){Text("Cerrar")}})
}
