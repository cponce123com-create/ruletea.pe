package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.*
import java.util.UUID

@Composable
internal fun ParticipantBatchDialog(ops: EventOperations,close: ()->Unit,register: (EventCommand.RegisterBatch)->Unit,
    busy: Boolean=false,status: String="",operationRevision: Long=0) {
    var raw by remember { mutableStateOf("") }
    var reviewed by remember { mutableStateOf(false) }
    var allowDuplicates by remember { mutableStateOf(false) }
    var tooLong by remember { mutableStateOf(false) }
    var submission by remember { mutableStateOf<Pair<Long,List<FreeParticipant>>?>(null) }
    var failure by remember { mutableStateOf("") }
    val pending=submission
    val waiting=pending!=null || busy
    val latestClose by rememberUpdatedState(close)
    LaunchedEffect(pending,operationRevision,ops.participants,busy) {
        val attempt=pending ?: return@LaunchedEffect
        if(busy || operationRevision==attempt.first) return@LaunchedEffect
        val stored=ops.participants.associateBy { it.id }
        if(attempt.second.all { stored[it.id]==it }) latestClose()
        else {
            failure=status.ifBlank { "No se confirmó la inscripción. Revisa los registros antes de volver a intentar." }
            submission=null
        }
    }
    val focus=LocalFocusManager.current
    val preview=remember(raw,ops.participants) { ParticipantBatch.preview(raw,ops.participants) }
    AlertDialog(onDismissRequest={if(!waiting) close()},title={Text(if(reviewed) "Revisar participantes" else "Agregar varios participantes")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(waiting) { LinearProgressIndicator(Modifier.fillMaxWidth());Text("Confirmando la inscripción en el almacenamiento local.",modifier=Modifier.testTag("batch-saving").semantics { liveRegion=LiveRegionMode.Polite }) }
            if(failure.isNotBlank()) Text(failure,color=MaterialTheme.colorScheme.error,modifier=Modifier.testTag("batch-failure").semantics { liveRegion=LiveRegionMode.Polite })
            if(!reviewed) {
                Text("Pega un nombre por línea. Se asignarán números consecutivos sin cambiar los anteriores.")
                OutlinedTextField(raw,{ value ->
                    tooLong=value.length>ParticipantBatch.MAX_TEXT
                    if(!tooLong) raw=value
                    allowDuplicates=false;failure=""
                },enabled=!waiting,modifier=Modifier.fillMaxWidth().testTag("batch-names"),label={Text("Nombres")},minLines=4,maxLines=7,keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done))
                if(tooLong) Text("El texto es demasiado largo. Divide la lista en grupos.",color=StudioGold)
            }
            Text(preview.rows.size.toString()+" nombres · "+preview.remaining+" espacios disponibles",
                style=MaterialTheme.typography.bodyMedium,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
            if(preview.tooLarge || preview.rows.size>preview.remaining) Text("La lista supera el espacio disponible. Reduce la cantidad.",color=StudioGold)
            if(preview.invalid>0) Text(preview.invalid.toString()+" nombres no válidos: usa de 1 a 60 caracteres sin controles.",color=StudioGold)
            if(preview.duplicates>0) Text(preview.duplicates.toString()+" posibles duplicados. Revisa antes de confirmar.",color=StudioGold)
            if(reviewed) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max=200.dp).testTag("batch-review"),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    items(preview.rows,key={it.line}) { row ->
                        Column {
                            Text(row.line.toString()+". "+row.alias,style=MaterialTheme.typography.bodyMedium)
                            if(row.invalid || row.duplicate) Text(if(row.invalid) "Nombre no válido" else "Posible duplicado",style=MaterialTheme.typography.labelSmall,color=StudioGold)
                        }
                    }
                }
                if(preview.duplicates>0) Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(allowDuplicates,enabled=!waiting,role=Role.Checkbox,onValueChange={allowDuplicates=it}).testTag("batch-allow-duplicates"),
                    verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(allowDuplicates,onCheckedChange=null,enabled=!waiting)
                    Text("Confirmo que deseo registrar también los nombres repetidos.",Modifier.weight(1f))
                }
            }
        }
    },confirmButton={
        TextButton(onClick={
            if(!reviewed) {focus.clearFocus();reviewed=true}
            else if(!waiting && preview.canRegister(allowDuplicates)) {
                val list=preview.rows.map { FreeParticipant(UUID.randomUUID().toString(),it.alias) }
                failure="";submission=operationRevision to list
                register(EventCommand.RegisterBatch(list))
            }
        },enabled=!waiting && (if(reviewed) preview.canRegister(allowDuplicates) else !tooLong && preview.rows.isNotEmpty() && !preview.tooLarge),
            modifier=Modifier.heightIn(min=48.dp).testTag("batch-confirm")) { Text(if(reviewed) "Registrar lista" else "Revisar participantes") }
    },dismissButton={
        TextButton(onClick={if(reviewed) {reviewed=false;allowDuplicates=false;failure=""} else close()},enabled=!waiting,modifier=Modifier.heightIn(min=48.dp)) { Text(if(reviewed) "Editar lista" else "Cancelar") }
    })
}
