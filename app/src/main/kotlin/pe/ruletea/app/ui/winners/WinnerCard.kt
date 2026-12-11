package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.*

@Composable
internal fun WinnerCard(r: RoundRecord,prize: String,status: String,winner: WinnerRound?,participant: String?,alias: String?,
    editable: Boolean,canDeliver: Boolean,assign: ()->Unit,deliver: ()->Unit) {
    StudioCard(prize,"Ronda: "+r.roundId.take(12)) {
        Text(status,color=StudioGold)
        winner?.let { w ->
            if(w.ticket!=null && alias==null) Text("Número: "+w.ticket.toString().padStart(2,'0'))
            w.linkedRoundId?.let { linked -> Text("Vinculado a: "+linked.take(12),style=MaterialTheme.typography.bodySmall) }
        }
        if(r.status==RoundStatus.RECOVERED) Text("Presentación no confirmada; no adjudicable.")
        if(participant!=null && r.status==RoundStatus.REVEALED)
            Text(alias ?: participant)
        if(editable && r.status==RoundStatus.REVEALED && participant==null)
            Button(onClick=assign,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("ops-assign-"+r.roundId)) { Text("Registrar ganador") }
        if(editable && canDeliver && participant!=null)
            OutlinedButton(onClick=deliver,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) { Text("Registrar entrega") }
    }
}
