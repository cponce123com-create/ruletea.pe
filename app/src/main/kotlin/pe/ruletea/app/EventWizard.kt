package pe.ruletea.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

/** Three steps; nothing is saved until the final confirmation. */
@Composable
internal fun EventWizard(dismiss: ()->Unit,create: (ShowSettings)->Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var template by rememberSaveable { mutableStateOf(EventTemplate.CUSTOM.name) }
    var name by rememberSaveable { mutableStateOf("") }
    var count by rememberSaveable { mutableIntStateOf(12) }
    var duration by rememberSaveable { mutableIntStateOf(30) }
    var themeName by rememberSaveable { mutableStateOf(StageTheme.GOLD.name) }
    val selected=EventTemplate.valueOf(template)
    val theme=StageTheme.valueOf(themeName)
    val valid=name.trim().isNotEmpty()
    val scroll=rememberScrollState()
    val keyboard=LocalSoftwareKeyboardController.current
    LaunchedEffect(step) { scroll.scrollTo(0) }

    Dialog(onDismissRequest=dismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.padding(16.dp).widthIn(max=580.dp).fillMaxWidth(),
            shape=StudioTokens.largeShape,color=StudioPanel,border=BorderStroke(1.dp,StudioLine)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                Column(Modifier.heightIn(max=maxHeight).padding(StudioTokens.cardPadding),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        StudioMark(Modifier.size(36.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Nuevo evento",style=MaterialTheme.typography.titleLarge,modifier=Modifier.semantics { heading() })
                            Text("Paso "+(step+1)+" de 3",style=MaterialTheme.typography.labelMedium,color=StudioMuted)
                        }
                        TextButton(onClick=dismiss) { Text("Cerrar") }
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        repeat(3) { index -> Box(Modifier.weight(1f).height(4.dp).background(if(index<=step) StudioGold else StudioLine,StudioTokens.smallShape)) }
                    }
                    Column(Modifier.weight(1f,fill=false).verticalScroll(scroll).fillMaxWidth(),
                        verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        when(step) {
                            0 -> {
                                Text("Elige una plantilla",style=MaterialTheme.typography.headlineSmall)
                                Text("Todas se pueden personalizar después.",color=StudioMuted,style=MaterialTheme.typography.bodyMedium)
                                Column(Modifier.selectableGroup(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    EventTemplate.entries.forEach { item ->
                                        val active=item==selected
                                        Surface(shape=StudioTokens.mediumShape,color=if(active) StudioRaised else StudioBackground,
                                            border=BorderStroke(1.dp,if(active) StudioGold else StudioLine)) {
                                            Row(Modifier.fillMaxWidth().selectable(active,role=Role.RadioButton,onClick={
                                                template=item.name;count=item.count;duration=item.seconds;themeName=item.theme.name
                                            }).testTag("template-"+item.name).heightIn(min=60.dp).padding(12.dp),
                                                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                                Box(Modifier.size(36.dp).background(Color(item.theme.light),StudioTokens.smallShape),contentAlignment=Alignment.Center) {
                                                    StudioGlyph(StudioPage.WHEEL,Color(item.theme.accent))
                                                }
                                                Column(Modifier.weight(1f)) {
                                                    Text(item.display,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.titleSmall)
                                                    Text(item.description,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                                }
                                                RadioButton(active,onClick=null)
                                            }
                                        }
                                    }
                                }
                            }
                            1 -> {
                                Text("Configura la ruleta",style=MaterialTheme.typography.headlineSmall)
                                OutlinedTextField(name,{name=it.take(80)},label={Text("Nombre del evento")},
                                    singleLine=true,modifier=Modifier.fillMaxWidth().testTag("wizard-title"),
                                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={keyboard?.hide()}),
                                    supportingText={Text(name.length.toString()+" / 80")})
                                Text("Casillas iguales",style=MaterialTheme.typography.titleSmall)
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick={count=(count-1).coerceAtLeast(2)},enabled=count>2,
                                        modifier=Modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).testTag("wizard-minus")) { Text("−") }
                                    Text(count.toString(),style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                                    OutlinedButton(onClick={count=(count+1).coerceAtMost(60)},enabled=count<60,
                                        modifier=Modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).testTag("wizard-plus")) { Text("+") }
                                }
                                Slider(count.toFloat(),{count=it.roundToInt().coerceIn(2,60)},valueRange=2f..60f)
                                Text("Duración: "+duration+" s",style=MaterialTheme.typography.titleSmall)
                                Slider(duration.toFloat(),{duration=it.roundToInt().coerceIn(10,90)},valueRange=10f..90f)
                                StudioChoice("Tema del escenario",theme,StageTheme.entries.toList(),{it.display},{themeName=it.name})
                            }
                            else -> {
                                Text("Revisa tu evento",style=MaterialTheme.typography.headlineSmall)
                                val preview=remember(name,count,duration,template,themeName) {
                                    selected.create(name,count,duration,theme)
                                }
                                StudioCard(name.trim(),selected.display+" · "+theme.display) {
                                    WheelArtwork(preview,{0f},{false},Modifier.fillMaxWidth().height(180.dp))
                                    if(count>36) WheelLegendButton(preview.wheel)
                                    Text(count.toString()+" casillas · "+duration+" segundos",color=StudioGold,fontWeight=FontWeight.Medium)
                                    Text("Evento de premios. Personaliza las casillas; todas tienen el mismo tamaño.",style=MaterialTheme.typography.bodyMedium,color=StudioMuted)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick={if(step==0) dismiss() else step--},modifier=Modifier.weight(1f).heightIn(min=48.dp)) {
                            Text(if(step==0) "Cancelar" else "Atrás")
                        }
                        Button(onClick={
                            keyboard?.hide()
                            if(step<2) step++ else create(selected.create(name,count,duration,theme))
                        },enabled=step==0 || valid,modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag("wizard-next")) {
                            Text(if(step==2) "Crear evento" else "Continuar")
                        }
                    }
                }
            }
        }
    }
}
