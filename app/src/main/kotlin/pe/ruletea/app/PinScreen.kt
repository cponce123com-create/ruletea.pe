package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.ruletea.engine.AdminPin

@Composable
internal fun PinScreen(store: PinStore, unlock: ()->Unit) {
    val setup=!store.configured()
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var remaining by remember { mutableLongStateOf(store.remainingSeconds()) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit) { while(true) { remaining=store.remainingSeconds(); delay(500) } }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("RULETEA.PE",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary)
            Text(if(setup) "Configura tu PIN administrativo" else "Acceso administrativo",style=MaterialTheme.typography.titleLarge)
            Text(if(setup) "Elige entre 6 y 10 dígitos. Conserva tu PIN: no existe recuperación remota." else "Introduce tu PIN para editar eventos y configuraciones.")
            PinField(pin,{pin=it;error=""},"PIN",!busy)
            if(setup) PinField(confirmation,{confirmation=it;error=""},"Repetir PIN",!busy)
            if(remaining>0) Text("Demasiados intentos. Vuelve a intentar en "+remaining+" s.",color=MaterialTheme.colorScheme.error)
            if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
            Button(onClick={
                busy=true
                val input=pin
                scope.launch {
                    val ok=withContext(Dispatchers.Default) { runCatching { if(setup) store.create(input) else store.verify(input) }.getOrDefault(false) }
                    pin=""; confirmation=""; busy=false
                    if(ok) unlock() else error="No se pudo validar el PIN."
                }
            },enabled=!busy && remaining==0L && AdminPin.valid(pin) && (!setup || pin==confirmation),modifier=Modifier.fillMaxWidth()) {
                Text(if(busy) "Verificando..." else if(setup) "Crear PIN y continuar" else "Desbloquear")
            }
            Text("Protección local del administrador. No sustituye la seguridad del sistema Android.",style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun PinField(value: String, change: (String)->Unit, label: String, enabled: Boolean=true) {
    OutlinedTextField(value,{ change(it.filter { c -> c in '0'..'9' }.take(10)) },label={Text(label)},enabled=enabled,
        modifier=Modifier.fillMaxWidth(),singleLine=true,visualTransformation=PasswordVisualTransformation(),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
}

@Composable
internal fun ChangePinDialog(store: PinStore, dismiss: ()->Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var remaining by remember { mutableLongStateOf(store.remainingSeconds()) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit) { while(true) { remaining=store.remainingSeconds(); delay(500) } }
    AlertDialog(onDismissRequest={if(!busy) dismiss()},title={Text("Cambiar PIN")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            PinField(old,{old=it;failed=false},"PIN actual",!busy)
            PinField(new,{new=it},"PIN nuevo",!busy)
            PinField(repeat,{repeat=it},"Repetir PIN nuevo",!busy)
            if(failed) Text("No se pudo cambiar el PIN.",color=MaterialTheme.colorScheme.error)
            if(remaining>0) Text("Bloqueado temporalmente: "+remaining+" s")
        }
    },confirmButton={
        TextButton(onClick={
            busy=true
            val previous=old
            val replacement=new
            scope.launch {
                val ok=withContext(Dispatchers.Default) { runCatching { store.change(previous,replacement) }.getOrDefault(false) }
                busy=false
                if(ok) dismiss() else { old=""; failed=true }
            }
        },enabled=!busy && remaining==0L && AdminPin.valid(old) && AdminPin.valid(new) && new==repeat) { Text("Cambiar") }
    },dismissButton={TextButton(onClick=dismiss,enabled=!busy){Text("Cancelar")}})
}
