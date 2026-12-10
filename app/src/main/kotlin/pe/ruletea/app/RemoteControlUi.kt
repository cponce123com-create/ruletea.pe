package pe.ruletea.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CancellationException
import pe.ruletea.engine.*

internal enum class RemoteLinkState { OFF, PREPARING, INVITING, APPROVAL, CONNECTED }

internal fun RemoteDecision.description(): String=when(this) {
    RemoteDecision.ACCEPTED -> "Comando confirmado"
    RemoteDecision.NO_SESSION -> "Sesión cerrada"
    RemoteDecision.EXPIRED -> "Sesión vencida"
    RemoteDecision.UNAUTHORIZED -> "Conexión no autorizada"
    RemoteDecision.REPLAY -> "Secuencia inválida"
    RemoteDecision.BUSY -> "Hay una ronda en curso"
    RemoteDecision.PAUSED -> "Nuevos giros en pausa"
    RemoteDecision.NOT_READY -> "Escenario no disponible"
}

@Composable
internal fun RemoteHostDialog(state: RemoteLinkState,code: String,status: String,control: HostControlState,
    start: ()->Unit,approve: ()->Unit,disconnect: ()->Unit,hide: ()->Unit) {
    val context=LocalContext.current
    var copied by remember(code) { mutableStateOf(false) }
    AlertDialog(onDismissRequest=hide,properties=DialogProperties(securePolicy=SecureFlagPolicy.SecureOn),
        title={Text("Control remoto local")},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Usa otro teléfono con Ruletea.pe en la misma red Wi-Fi. La selección de resultados sigue siendo exclusiva del anfitrión.")
                when(state) {
                    RemoteLinkState.OFF -> Text("Genera una invitación solo cuando el operador esté presente.",color=StudioMuted)
                    RemoteLinkState.PREPARING -> { LinearProgressIndicator(Modifier.fillMaxWidth());Text("Preparando conexión segura") }
                    RemoteLinkState.INVITING -> {
                        Text("Invitación privada · válida hasta 2 minutos",color=StudioGold)
                        Text(code,fontFamily=FontFamily.Monospace,style=MaterialTheme.typography.bodySmall,modifier=Modifier.testTag("remote-invitation"))
                        TextButton(onClick={
                            val clip=ClipData.newPlainText("Invitación Ruletea",code)
                            clip.description.extras=PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE",true) }
                            copied=runCatching { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip) }.isSuccess
                        },modifier=Modifier.testTag("remote-copy")) { Text(if(copied) "Código copiado" else "Copiar código privado") }
                        Text("Transfiere el código completo al operador por un medio privado. No lo publiques ni lo proyectes. Si sales del escenario se cancela.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                    }
                    RemoteLinkState.APPROVAL -> {
                        StudioStatus("SOLICITUD RECIBIDA")
                        Text("El otro teléfono presentó la invitación correcta. Confirma únicamente si es el operador que tienes delante.")
                    }
                    RemoteLinkState.CONNECTED -> {
                        StudioStatus("MANDO CONECTADO")
                        Text(if(control.running) "Ronda en curso" else if(control.paused) "Nuevos giros en pausa" else "Escenario disponible")
                        Text(if(control.muted) "Audio silenciado" else "Audio habilitado según configuración")
                        Text("La sesión termina al desconectar, salir del primer plano o vencer.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                    }
                }
                if(status.isNotBlank()) Text(status,style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            }
        },confirmButton={
            when(state) {
                RemoteLinkState.OFF -> TextButton(onClick=start,modifier=Modifier.testTag("remote-enable")){Text("Generar invitación")}
                RemoteLinkState.APPROVAL -> TextButton(onClick=approve,modifier=Modifier.testTag("remote-approve")){Text("Autorizar mando")}
                RemoteLinkState.CONNECTED -> TextButton(onClick=hide){Text("Ocultar")}
                else -> TextButton(onClick=disconnect){Text("Cancelar invitación")}
            }
        },dismissButton={
            TextButton(onClick=if(state==RemoteLinkState.OFF) hide else disconnect,modifier=Modifier.testTag("remote-disconnect")){
                Text(if(state==RemoteLinkState.OFF) "Cerrar" else if(state==RemoteLinkState.APPROVAL) "Rechazar" else "Desconectar")
            }
        })
}

@Composable
internal fun RemoteClientScreen(foreground: Boolean,back: ()->Unit) {
    val context=LocalContext.current
    var text by remember { mutableStateOf("") }
    var transport by remember { mutableStateOf<RemoteClientTransport?>(null) }
    var invitation by remember { mutableStateOf<LanInvitation?>(null) }
    var connected by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf(HostControlState()) }
    var status by remember { mutableStateOf("Sin conexión") }
    var pending by remember { mutableStateOf(false) }
    fun disconnect() {
        val active=transport
        transport=null
        active?.close()
        invitation?.close();invitation=null
        text="";connected=false;pending=false;state=HostControlState();status="Desconectado"
    }
    BackHandler { disconnect();back() }
    DisposableEffect(context) {
        val lifecycle=(context as? LifecycleOwner)?.lifecycle
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) disconnect()
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer);disconnect() }
    }
    LaunchedEffect(foreground) { if(!foreground) disconnect() }
    LaunchedEffect(transport) {
        val active=transport ?: return@LaunchedEffect
        val invite=invitation ?: return@LaunchedEffect
        try {
            active.run(context.applicationContext,invite,{status="Esperando autorización del anfitrión"},{
                connected=true;status="Conexión segura activa"
            },{ request,response ->
                state=response.state
                if(request.action!=RemoteAction.STATUS) { pending=false;status=response.decision.description() }
            })
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { if(transport===active) status="Conexión cerrada o rechazada. Revisa Wi-Fi e invitación." }
        finally {
            active.close();invite.close()
            if(transport===active) {
                transport=null;invitation=null;connected=false;pending=false;state=HostControlState()
                if(status=="Conexión segura activa") status="Sesión finalizada"
            }
        }
    }
    fun send(action: RemoteAction) {
        if(connected && !pending && foreground && transport?.send(action)==true) {
            pending=true;status="Enviando comando…"
        }
    }
    Surface(Modifier.fillMaxSize(),color=StudioBackground) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick={disconnect();back()}) { Text("Atrás") }
                Text("RULETEA.PE",color=StudioGold,style=MaterialTheme.typography.titleMedium)
            }
            Text("Mando remoto",style=MaterialTheme.typography.headlineMedium)
            Text("Control de un escenario gratuito en la misma red Wi-Fi",color=StudioMuted)
            StudioCard("Conexión",status) {
                StudioStatus(if(connected) "CONECTADO" else if(transport!=null) "CONECTANDO" else "SIN CONEXIÓN",warning=!connected)
                if(transport==null) {
                    OutlinedTextField(text,{text=it.take(120)},label={Text("Invitación privada RT1")},
                        visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
                        singleLine=true,modifier=Modifier.fillMaxWidth().testTag("remote-client-code"))
                    Button(onClick={
                        val parsed=runCatching { LanInvitation.parse(text) }.getOrNull()
                        text=""
                        if(parsed==null) status="Código de invitación no válido"
                        else if(foreground) { invitation=parsed;status="Comprobando identidad del anfitrión";transport=RemoteClientTransport() }
                        else parsed.close()
                    },enabled=foreground && text.trim().length==98,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("remote-client-connect")) { Text("Conectar") }
                } else {
                    OutlinedButton(onClick={disconnect()},modifier=Modifier.fillMaxWidth().testTag("remote-client-stop")){Text("Desconectar")}
                }
            }
            if(connected) RemoteCommandPanel(state,pending,::send)
            Text("No puedes elegir el resultado, acceder al inventario ni interrumpir un giro iniciado.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
        }
    }
}

@Composable
internal fun RemoteCommandPanel(state: HostControlState,pending: Boolean,send: (RemoteAction)->Unit) {
    StudioCard("Control del escenario") {
        Text(when { state.running -> "Ronda en curso";state.paused -> "En pausa";state.ready -> "Listo para iniciar";else -> "Preparando escenario" },
            style=MaterialTheme.typography.titleLarge,color=StudioGold)
        Button(onClick={send(RemoteAction.START)},enabled=state.ready && !state.running && !state.paused && !pending,
            modifier=Modifier.fillMaxWidth().heightIn(min=56.dp).testTag("remote-start")){Text("Iniciar demostración")}
        OutlinedButton(onClick={send(if(state.paused) RemoteAction.RESUME_STARTS else RemoteAction.PAUSE_STARTS)},enabled=!pending,
            modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("remote-pause")){Text(if(state.paused) "Permitir nuevos giros" else "Pausar nuevos giros")}
        OutlinedButton(onClick={send(if(state.muted) RemoteAction.UNMUTE else RemoteAction.MUTE)},enabled=!pending,
            modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("remote-mute")){Text(if(state.muted) "Restaurar audio" else "Silenciar audio")}
        if(pending) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
