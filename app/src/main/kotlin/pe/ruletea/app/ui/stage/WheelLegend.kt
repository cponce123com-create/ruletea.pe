package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.WheelConfig
import pe.ruletea.engine.WheelFace

/** The same ordered face labels used by both renderers, exposed as text for accessibility. */
@Composable
internal fun WheelLegendButton(wheel: WheelConfig,modifier: Modifier=Modifier) {
    val face=remember(wheel.segments) { WheelFace(wheel.segments) }
    var expanded by remember(wheel.segments) { mutableStateOf(false) }
    if(face.needsLegend) Text("Los códigos de la rueda identifican las casillas de esta lista. El resultado mostrará su etiqueta completa.",style=MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick={expanded=true},modifier=modifier.fillMaxWidth().heightIn(min=48.dp).testTag("wheel-legend-open")) { Text("Consultar casillas · "+wheel.segments.size) }
    if(expanded) AlertDialog(onDismissRequest={expanded=false},title={Text("Casillas del giro")},text={
        LazyColumn(Modifier.fillMaxWidth().heightIn(max=360.dp).testTag("wheel-legend-list"),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            itemsIndexed(wheel.segments) { index,_ ->
                Text(face.legend(index),modifier=Modifier.fillMaxWidth().padding(vertical=4.dp).testTag("wheel-legend-"+index))
                HorizontalDivider()
            }
        }
    },confirmButton={TextButton(onClick={expanded=false},modifier=Modifier.heightIn(min=48.dp)) { Text("Cerrar") }})
}
