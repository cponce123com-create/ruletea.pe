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
internal fun ParticipantCard(person: FreeParticipant,number: Int,eligible: Boolean,confirmed: Boolean,deliveries: Int,
    editable: Boolean,edit: ()->Unit,retire: ()->Unit) {
    StudioCard(person.alias,"Número gratuito: "+number.toString().padStart(2,'0')) {
        Text(when { person.retired -> "Retirado";!eligible -> "Excluido: ya ganó";confirmed -> "Ya ganó · elegible";else -> "Elegible" },color=if(eligible) StudioTeal else StudioMuted)
        Text(deliveries.toString()+" entregas registradas",style=MaterialTheme.typography.bodySmall)
        StudioPair({ m -> OutlinedButton(onClick=edit,enabled=editable,modifier=m.heightIn(min=48.dp).testTag("ops-edit-person-"+person.id)) { Text("Editar") } },
            { m -> OutlinedButton(onClick=retire,enabled=editable,modifier=m.heightIn(min=48.dp).testTag("ops-retire-person-"+person.id)) { Text(if(person.retired) "Reactivar" else "Retirar") } })
    }
}
