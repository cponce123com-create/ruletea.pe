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
import androidx.compose.runtime.saveable.rememberSaveable
import pe.ruletea.engine.SetupStep
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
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

@Composable
internal fun StudioShortcut(page:StudioPage,description:String,click:()->Unit) {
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
            OutlinedButton(onClick={expanded=true},enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).semantics { stateDescription=label+": "+display(selected) },shape=StudioTokens.mediumShape,
                contentPadding=PaddingValues(horizontal=12.dp,vertical=10.dp)) {
                Text(display(selected),Modifier.weight(1f),color=if(enabled) StudioText else StudioMuted)
                Text("⌄",color=StudioGold,fontSize=19.sp)
            }
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                options.forEach { value ->
                    val active=value==selected
                    DropdownMenuItem(text={Text(display(value),color=if(active) StudioGold else StudioText)},onClick={expanded=false;change(value)},modifier=Modifier.heightIn(min=48.dp).semantics { this.selected=active })
                }
            }
        }
    }
}

@Composable
internal fun StudioSwitch(label:String,checked:Boolean,change:(Boolean)->Unit,description:String?=null) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(value=checked,role=Role.Switch,onValueChange=change),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Medium)
            if(description!=null) Text(description,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
        }
        Switch(checked,onCheckedChange=null)
    }
}

@Composable
internal fun HistoryRow(entry:ResultEntry) {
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
internal fun ConfirmStudio(title:String,message:String,action:String,close:()->Unit,confirm:()->Unit) {
    AlertDialog(onDismissRequest=close,title={Text(title)},text={Column(Modifier.verticalScroll(rememberScrollState())) { Text(message) }},confirmButton={TextButton(onClick=confirm,modifier=Modifier.heightIn(min=48.dp)){Text(action)}},dismissButton={TextButton(onClick=close,modifier=Modifier.heightIn(min=48.dp)){Text("Cancelar")}})
}

@Composable
internal fun SlotDialog(slot:DraftSlot,theme:StageTheme,index:Int,count:Int,canImport:Boolean,close:()->Unit,save:(DraftSlot)->Unit,importImage:()->Unit,remove:()->Unit,move:(Int)->Unit) {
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
            StudioPair({ m -> OutlinedButton(onClick={move(-1)},enabled=index>0 && !modified,modifier=m.heightIn(min=48.dp)){Text("↑ Subir")} },
                { m -> OutlinedButton(onClick={move(1)},enabled=index<count-1 && !modified,modifier=m.heightIn(min=48.dp)){Text("↓ Bajar")} })
            TextButton(onClick={deleting=true},enabled=count>2){Text("Eliminar casilla",color=MaterialTheme.colorScheme.error)}
        }
    },confirmButton={
        if(deleting) TextButton(onClick=remove){Text("Eliminar",color=MaterialTheme.colorScheme.error)}
        else TextButton(onClick={save(slot.copy(label=label.trim(),color=color,imageId=image))},enabled=label.isNotBlank() && parsedColor!=null){Text("Aplicar")}
    },dismissButton={TextButton(onClick={if(deleting) deleting=false else close()}){Text("Cancelar")}})
}
