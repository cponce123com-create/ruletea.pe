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
internal fun PrizeCard(gift: EventGift,ops: EventOperations,settings: ShowSettings,editable: Boolean,
    edit: ()->Unit,photo: ()->Unit,retire: ()->Unit,clearPhoto: ()->Unit) {
    StudioCard(gift.label) {
        if(gift.retired) StudioStatus("RETIRADO",warning=true)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            if(gift.imageId!=null) AssetThumbnail(gift.imageId,Modifier.size(64.dp),true)
            Column(Modifier.weight(1f)) {
                Text(ops.available(gift).toString()+" disponibles",style=MaterialTheme.typography.titleMedium,color=StudioGold)
                Text("Total: "+gift.quantity+" · Entregadas: "+ops.delivered(gift.id),style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick=edit,enabled=editable,modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag("ops-edit-gift-"+gift.id)) { Text("Editar") }
            OutlinedButton(onClick=photo,enabled=editable,modifier=Modifier.weight(1f).heightIn(min=48.dp)) { Text("Foto") }
        }
        OutlinedButton(onClick=retire,enabled=editable,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("ops-retire-gift-"+gift.id)) { Text(if(gift.retired) "Reactivar" else "Retirar obsequio") }
        if(gift.imageId!=null) TextButton(onClick=clearPhoto,enabled=editable) { Text("Quitar foto") }
        if(settings.wheel.segments.none { gift.matches(it.label) }) Text("No hay una casilla con esta etiqueta en la configuración actual.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
    }
}
