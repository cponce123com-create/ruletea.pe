package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Password is not saveable, not sent to logs and not persisted with the admin PIN. */
@Composable
internal fun SecureBackupDialog(restore: Boolean,dismiss: ()->Unit,confirm: (CharArray)->Unit,archiveTitle: String?=null) {
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var typedTitle by remember { mutableStateOf("") }
    var acknowledged by remember { mutableStateOf(false) }
    val valid=password.length in 12..128 && password.any { !it.isWhitespace() } && (restore || password==repeated) &&
        (archiveTitle==null || (typedTitle==archiveTitle && acknowledged))
    fun close() { password="";repeated="";dismiss() }
    AlertDialog(onDismissRequest={close()},title={Text(if(archiveTitle!=null) "Archivar evento cerrado" else if(restore) "Restaurar evento cifrado" else "Crear respaldo cifrado")},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(archiveTitle!=null) {
                    Text("Evento: "+archiveTitle,style=MaterialTheme.typography.titleMedium)
                    Text("Se trasladará el evento cerrado y sus registros locales a un archivo cifrado nuevo. Solo se quitarán de la biblioteca si se puede volver a leer y verificar el respaldo completo. Guarda el archivo y su contraseña; podrás restaurar el evento cerrado más adelante.",color=StudioGold)
                    OutlinedTextField(typedTitle,{typedTitle=it.take(80);acknowledged=false},label={Text("Escribe el nombre exacto del evento")},modifier=Modifier.fillMaxWidth().testTag("archive-title"))
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(acknowledged,{acknowledged=it},modifier=Modifier.testTag("archive-acknowledge"))
                        Text("Confirmo el traslado fuera de la biblioteca y conservaré el respaldo.",Modifier.weight(1f))
                    }
                }
                Text(if(restore) "Importa un evento con sus registros y fotos. No sobrescribe eventos existentes. Si se superan 100 rondas, podrás revisar cuáles saldrán del historial antes de confirmar."
                    else "Incluye el evento actual, fotos internas, inventario, participantes, entregas e historial retenido. No incluye PIN ni otros eventos.")
                Text("Usa una frase de contraseña exclusiva y guárdala en un lugar seguro. Sin ella no se puede recuperar el archivo.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                OutlinedTextField(password,{password=it.take(128)},label={Text("Contraseña del respaldo")},
                    singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
                    modifier=Modifier.fillMaxWidth().testTag("backup-password"))
                if(!restore) OutlinedTextField(repeated,{repeated=it.take(128)},label={Text("Repetir contraseña")},
                    singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
                    modifier=Modifier.fillMaxWidth().testTag("backup-repeat"))
                Text("Mínimo 12 caracteres; preferiblemente una frase larga y única.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            }
        },confirmButton={TextButton(onClick={
            if(valid) { val secret=password.toCharArray();password="";repeated="";confirm(secret) }
        },enabled=valid,modifier=Modifier.testTag("backup-confirm")) { Text(if(archiveTitle!=null) "Verificar y archivar" else if(restore) "Elegir archivo" else "Guardar archivo") }},
        dismissButton={TextButton(onClick={close()}){Text("Cancelar")}})
}

/** The review is shown only after the administrator authenticates again. */
@Composable
internal fun RestoreHistoryDialog(review: RestoreHistoryReview,cancel: ()->Unit,confirm: ()->Unit) {
    val rows=review.merge.discarded
    val formatter=remember { DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm",Locale("es","PE")).withZone(ZoneId.systemDefault()) }
    AlertDialog(onDismissRequest=cancel,title={Text("Revisar historial antes de restaurar")},text={
        Column(Modifier.verticalScroll(rememberScrollState()).testTag("restore-loss-list"),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Se conservarán las 100 rondas más recientes. Estas "+rows.size+" rondas saldrán del historial general.")
            Text("Los archivos de ganadores, participantes y entregas que ya estén guardados por evento no se eliminarán. Los registros antiguos sin copia en esos archivos ya no aparecerán en el historial.",style=MaterialTheme.typography.bodySmall)
            rows.forEachIndexed { index,row ->
                Text((index+1).toString()+". "+row.event+" · "+row.label,style=MaterialTheme.typography.bodyMedium)
                Text(formatter.format(Instant.ofEpochMilli(row.time))+" · "+(if(row.status==pe.ruletea.engine.RoundStatus.RECOVERED) "Interrumpida" else "Confirmada")+
                    if(row.roundId.isBlank()) " · Registro antiguo" else " · "+row.roundId,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                HorizontalDivider()
            }
        }
    },confirmButton={TextButton(onClick=confirm,modifier=Modifier.testTag("restore-loss-confirm")) { Text("Restaurar y conservar 100") }},
        dismissButton={TextButton(onClick=cancel,modifier=Modifier.testTag("restore-loss-cancel")){Text("Cancelar")}})
}
