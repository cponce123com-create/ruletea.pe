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
import pe.ruletea.engine.BackupEnvelope

/** Password is not saveable, not sent to logs and not persisted with the admin PIN. */
@Composable
internal fun SecureBackupDialog(restore: Boolean,dismiss: ()->Unit,confirm: (CharArray)->Unit) {
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    val valid=password.length in 12..128 && password.any { !it.isWhitespace() } && (restore || password==repeated)
    fun close() { password="";repeated="";dismiss() }
    AlertDialog(onDismissRequest={close()},title={Text(if(restore) "Restaurar evento cifrado" else "Crear respaldo cifrado")},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(if(restore) "Importa un evento con sus registros y fotos. No sobrescribe eventos existentes ni elimina rondas para liberar espacio."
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
        },enabled=valid,modifier=Modifier.testTag("backup-confirm")) { Text(if(restore) "Elegir archivo" else "Guardar archivo") }},
        dismissButton={TextButton(onClick={close()}){Text("Cancelar")}})
}
