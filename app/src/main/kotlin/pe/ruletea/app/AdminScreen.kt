package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.Segment
import pe.ruletea.engine.WheelConfig
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@Composable
internal fun AdminScreen(settings: ShowSettings, history: List<ResultEntry>, save: (ShowSettings)->Unit, open: ()->Unit) {
    var title by remember(settings) { mutableStateOf(settings.wheel.title) }
    var seconds by remember(settings) { mutableFloatStateOf(settings.wheel.durationSeconds.toFloat()) }
    var labels by remember(settings) { mutableStateOf(settings.wheel.segments.joinToString("\n") { it.label }) }
    var theme by remember(settings) { mutableStateOf(settings.theme) }
    var sound by remember(settings) { mutableStateOf(settings.sound) }
    var effects by remember(settings) { mutableStateOf(settings.effects) }
    var saved by remember { mutableStateOf(false) }
    val entries=labels.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val valid=title.isNotBlank() && title.trim().length<=80 && entries.size in 2..60 && entries.all { it.length<=40 }
    fun draft(): ShowSettings = ShowSettings(WheelConfig(title.trim(),entries.mapIndexed { i,s ->
        Segment(s,theme.colors[i%theme.colors.size])
    },seconds.roundToInt()),theme,sound,effects)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text("RULETEA.PE",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary)
            Text("Estudio de eventos · Demostración gratuita",style=MaterialTheme.typography.bodyMedium)
            Card {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text("01 · Evento",style=MaterialTheme.typography.titleLarge)
                    OutlinedTextField(title,{ title=it; saved=false },label={Text("Nombre del evento")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                    Text("Duración de ronda: "+seconds.roundToInt()+" s")
                    Slider(seconds,{seconds=it; saved=false},valueRange=10f..90f,steps=79)
                    Text("Incluye presentación, giro, revelación y celebración.",style=MaterialTheme.typography.bodySmall)
                }
            }
            Card {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("02 · Casillas",style=MaterialTheme.typography.titleLarge)
                    OutlinedTextField(labels,{labels=it;saved=false},label={Text("Una casilla por línea")},modifier=Modifier.fillMaxWidth().heightIn(min=150.dp,max=280.dp))
                    Text("Casillas: "+entries.size+" / 60")
                    if(!valid) Text("Completa el título y entre 2 y 60 casillas de hasta 40 caracteres.",color=MaterialTheme.colorScheme.error)
                    if(valid) WheelArtwork(draft(), {0f}, {false}, Modifier.fillMaxWidth().height(220.dp))
                }
            }
            Card {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text("03 · Producción visual",style=MaterialTheme.typography.titleLarge)
                    StageTheme.entries.forEach { item ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=theme==item,onClick={theme=item;saved=false})
                            Text(item.display)
                        }
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Sonidos de rueda",Modifier.weight(1f))
                        Switch(sound,{sound=it;saved=false})
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Efectos de iluminación y confeti",Modifier.weight(1f))
                        Switch(effects,{effects=it;saved=false})
                    }
                }
            }
            Button(onClick={save(draft());saved=true},enabled=valid,modifier=Modifier.fillMaxWidth()) { Text(if(saved) "Configuración guardada" else "Guardar configuración") }
            Button(onClick={save(draft());open()},enabled=valid,modifier=Modifier.fillMaxWidth()) { Text("Abrir escenario a pantalla completa") }
            Card {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("04 · Historial local",style=MaterialTheme.typography.titleLarge)
                    if(history.isEmpty()) Text("Aún no hay resultados.")
                    history.take(10).forEach {
                        Text(it.label,style=MaterialTheme.typography.titleMedium)
                        Text(it.event+" · "+DateFormat.getDateTimeInstance().format(Date(it.time)),style=MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                    Text("Se conservan hasta 100 resultados de demostración en este dispositivo.",style=MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
