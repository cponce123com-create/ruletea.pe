package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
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
    Surface(Modifier.fillMaxSize(),color=StudioBackground) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(StudioRaised,StudioBackground))).safeDrawingPadding().imePadding(),contentAlignment=Alignment.Center) {
            Column(Modifier.widthIn(max=460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)) {
                StudioMark(Modifier.size(88.dp))
                Text("RULETEA.PE",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=StudioText)
                Text("ESTUDIO DE EVENTOS",style=MaterialTheme.typography.labelMedium,letterSpacing=1.5.sp,color=StudioGold)
                StudioCard {
                    Text(if(setup) "Crea tu PIN" else "Bienvenido al estudio",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
                    Text(if(setup) "Protege la configuración con 6 a 10 dígitos. Guarda el PIN: no tiene recuperación remota." else "Introduce tu PIN para gestionar tus eventos.",style=MaterialTheme.typography.bodyMedium,color=StudioMuted)
                    PinField(pin,{pin=it;error=""},"PIN administrativo",!busy)
                    if(setup) PinField(confirmation,{confirmation=it;error=""},"Repetir PIN",!busy)
                    if(remaining>0) Text("Acceso bloqueado temporalmente · "+remaining+" s",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                    if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                    Button(onClick={
                        busy=true
                        val input=pin
                        scope.launch {
                            val ok=withContext(Dispatchers.IO) { runCatching { if(setup) store.create(input) else store.verify(input) }.getOrDefault(false) }
                            pin="";confirmation="";busy=false
                            if(ok) unlock() else error=if(store.available()) "PIN incorrecto. Comprueba los dígitos. Tras cinco intentos fallidos, la espera aumenta." else "Almacenamiento protegido no disponible. Reinicia la aplicación."
                        }
                    },enabled=store.available() && !busy && remaining==0L && AdminPin.valid(pin) && (!setup || pin==confirmation),
                        modifier=Modifier.fillMaxWidth().heightIn(min=50.dp),shape=RoundedCornerShape(12.dp)) {
                        if(busy) { CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp);Spacer(Modifier.width(10.dp)) }
                        Text(if(busy) "Verificando" else if(setup) "Crear PIN y continuar" else "Entrar al estudio")
                    }
                }
                StudioStatus("ACCESO LOCAL PROTEGIDO")
                Text("Sin cuenta en línea · Sin recuperación remota",style=MaterialTheme.typography.bodySmall,color=StudioMuted,textAlign=TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun PinField(value: String, change: (String)->Unit, label: String, enabled: Boolean=true) {
    OutlinedTextField(value,{ change(it.filter { c -> c in '0'..'9' }.take(10)) },label={Text(label)},enabled=enabled,
        modifier=Modifier.fillMaxWidth().testTag("pin-field-"+label),singleLine=true,visualTransformation=PasswordVisualTransformation(),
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
            if(failed) Text("No se pudo cambiar el PIN. Comprueba el PIN actual y la disponibilidad del almacenamiento.",color=MaterialTheme.colorScheme.error,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
            if(remaining>0) Text("Bloqueado temporalmente: "+remaining+" s")
        }
    },confirmButton={
        TextButton(onClick={
            busy=true
            val previous=old
            val replacement=new
            scope.launch {
                val ok=withContext(Dispatchers.IO) { runCatching { store.change(previous,replacement) }.getOrDefault(false) }
                busy=false
                if(ok) dismiss() else { old=""; failed=true }
            }
        },enabled=store.available() && !busy && remaining==0L && AdminPin.valid(old) && AdminPin.valid(new) && new==repeat) { Text("Cambiar") }
    },dismissButton={TextButton(onClick=dismiss,enabled=!busy){Text("Cancelar")}})
}
