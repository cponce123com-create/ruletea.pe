package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.EventOverview

@Composable
internal fun DeliverySummary(overview: EventOverview,delivered: Int) {
    Text("Pendientes con inventario: "+overview.controlledOutstanding+" · Entregadas: "+delivered,modifier=Modifier.testTag("ops-delivery-summary"))
    if(overview.unassignedOutstanding>0) Text("Sin ganador asignado: "+overview.unassignedOutstanding,color=StudioGold)
    if(overview.uncontrolledOutstanding>0) Text("Premios sin inventario: "+overview.uncontrolledOutstanding,color=StudioMuted)
    if(overview.missingStock>0) Text("Unidades faltantes: "+overview.missingStock,color=StudioGold)
    if(overview.historicalWithoutId>0) Text("Resultados antiguos sin ID: "+overview.historicalWithoutId,color=StudioMuted)
}

@Composable
internal fun CloseEventDialog(overview: EventOverview,cancel: ()->Unit,confirm: ()->Unit) {
    var accepted by remember(overview) { mutableStateOf(false) }
    AlertDialog(onDismissRequest=cancel,title={Text("¿Cerrar evento?")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("El cierre es irreversible: no podrás girar, editar ni registrar nuevas entregas. Los registros permanecerán disponibles para consulta.")
            if(overview.needsCloseReview) {
                DeliverySummary(overview,overview.delivered.size)
                Text("Se conservarán estos resultados sin resolver. Recomendamos cancelar y completar la gestión antes de cerrar.",color=StudioGold)
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(accepted,role=Role.Checkbox,onValueChange={accepted=it}).testTag("ops-close-accept"),
                    verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(accepted,onCheckedChange=null)
                    Text("Entiendo que las entregas pendientes quedarán sin resolver.",Modifier.weight(1f))
                }
            } else Text("No hay premios pendientes identificados.")
        }
    },confirmButton={TextButton(onClick=confirm,enabled=!overview.needsCloseReview || accepted,modifier=Modifier.heightIn(min=48.dp).testTag("ops-confirm-close")) { Text("Confirmar cierre") }},
        dismissButton={TextButton(onClick=cancel){Text("Cancelar")}})
}
