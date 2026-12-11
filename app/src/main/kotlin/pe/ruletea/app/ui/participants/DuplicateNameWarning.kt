package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.ParticipantEntry

@Composable
internal fun DuplicateNameWarning(matches: List<ParticipantEntry>,accepted: Boolean,change: (Boolean)->Unit) {
    if(matches.isEmpty()) return
    Text("Posible nombre repetido. Comprueba si ya tiene número.",color=StudioGold,modifier=Modifier.testTag("ops-duplicate-warning"))
    matches.take(5).forEach { Text(it.display,style=MaterialTheme.typography.bodySmall) }
    if(matches.size>5) Text("Y "+(matches.size-5)+" coincidencias más.")
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(accepted,role=Role.Checkbox,onValueChange=change).testTag("ops-duplicate-confirm"),
        verticalAlignment=Alignment.CenterVertically) {
        Checkbox(accepted,onCheckedChange=null)
        Text("Confirmo que son registros distintos o que deseo conservar este homónimo.",Modifier.weight(1f))
    }
}
