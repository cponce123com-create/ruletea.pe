package pe.ruletea.app

import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import kotlin.math.*

private fun DrawKind.stageLabel(): String=when(this) {
    DrawKind.PRIZE -> "RULETA DE PREMIOS"
    DrawKind.PARTICIPANT -> "RULETA DE PARTICIPANTES"
    DrawKind.NUMBER -> "RULETA NUMÉRICA"
    DrawKind.MIXED_PERSON -> "MIXTA · 1 DE 2 · PARTICIPANTE"
    DrawKind.MIXED_PRIZE -> "MIXTA · 2 DE 2 · PREMIO"
}

private fun ShowPhase.caption(): String=when(this) {
    ShowPhase.INTRO -> "PRESENTACIÓN"
    ShowPhase.LAUNCH -> "INICIO DEL GIRO"
    ShowPhase.CRUISE -> "GIRO"
    ShowPhase.BRAKE -> "FRENADO"
    ShowPhase.REVEAL -> "RESULTADO"
    ShowPhase.CELEBRATION -> "CELEBRACIÓN"
    ShowPhase.COMPLETE -> "RESULTADO FINAL"
}

@Composable
internal fun LiveStage(settings: ShowSettings, foreground: ()->Boolean, session: StageRoundSession, exit: ()->Unit, branding: pe.ruletea.engine.EventBranding=pe.ruletea.engine.EventBranding(),allowRemote: Boolean=false,people: List<FreeParticipant> = emptyList(),
    assignWinner: ((EventCommand.AssignWinner)->Unit)?=null,operations: EventOperations?=null,operationsBusy: Boolean=false,operationsStatus: String="") {
    val nextPlan=remember(operations,settings.wheel) {
        (operations ?: EventOperations(settings.id)).drawPlan(settings.wheel)
    }
    val latestPlan by rememberUpdatedState(nextPlan)
    val displayPlan by session.planState
    val stageSettings=settings.copy(wheel=displayPlan?.wheel ?: settings.wheel)
    val config=stageSettings.wheel
    val face=remember(config.segments) { WheelFace(config.segments) }
    val theme=settings.theme
    val context=LocalContext.current
    val latestOperations by rememberUpdatedState(operations)
    val latestOperationsBusy by rememberUpdatedState(operationsBusy)
    var nextPerson by remember { mutableStateOf<FreeParticipant?>(null) }
    val currentRoundId by session.idState
    var choosePerson by remember { mutableStateOf(false) }
    var chooseWinner by remember { mutableStateOf(false) }
    val latestForeground by rememberUpdatedState(foreground)
    val controls=remember(settings.id) { RemoteSessionGate { SystemClock.elapsedRealtime() } }
    DisposableEffect(controls) { onDispose { controls.hostReset() } }
    var audio by remember { mutableStateOf<StageAudio?>(null) }
    LaunchedEffect(settings.sound,settings.mix.music,context) {
        if(!settings.sound && !settings.mix.music) return@LaunchedEffect
        var created: StageAudio?=null
        try {
            withContext(Dispatchers.IO) { created=StageAudio.create(context.applicationContext) }
            audio=created
            awaitCancellation()
        } finally {
            if(audio===created) audio=null
            withContext(NonCancellable+Dispatchers.IO) { created?.close() }
        }
    }
    var wheelReady by remember { mutableStateOf(false) }
    val confirming by session.confirmingState
    val angle by session.angleState
    val phaseProgress by session.progressState
    val running by session.runningState
    val countdown by session.countdownState
    val phase by session.phaseState
    val selectedIndex by session.selectedState
    val storageError by session.errorState
    val inForeground=foreground()
    var remoteMuted by remember { mutableStateOf(false) }
    var remotePaused by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var narrator by remember { mutableStateOf<StageNarrator?>(null) }
    var narrationReady by remember { mutableStateOf(false) }
    DisposableEffect(settings.mix.narration,context) {
        narrationReady=false
        val created=if(settings.mix.narration) StageNarrator(context){ narrationReady=it } else null
        narrator=created
        onDispose { created?.close();narrator=null }
    }
    DisposableEffect(inForeground,running,settings.sound,settings.mix.music,settings.mix.narration,context) {
        val active=inForeground && running && (settings.sound || settings.mix.music || settings.mix.narration)
        val focus=if(active) StageFocus(context){ allowed ->
            focused=allowed
            if(!allowed) { audio?.stop();narrator?.stop() }
        } else null
        if(!active) { focused=false;audio?.stop();narrator?.stop() }
        val lifecycle=(context as? LifecycleOwner)?.lifecycle
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) {
                focus?.close();audio?.stop();narrator?.stop();focused=false
            }
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            focus?.close();audio?.stop();narrator?.stop()
        }
    }
    LaunchedEffect(audio,focused,running,inForeground,settings.mix,remoteMuted,phase) {
        val level=if(focused && running && inForeground && settings.mix.music && !remoteMuted) settings.mix.musicVolume/100f*CinematicMotion.musicGain(phase) else 0f
        audio?.music(level)
    }
    val result=selectedIndex?.let { config.segments[it].label }
    val resultPhoto=selectedIndex?.let { displayPlan?.fixedPrizeImageId ?: config.segments[it].imageId }
    val spinning=phase==ShowPhase.LAUNCH || phase==ShowPhase.CRUISE || phase==ShowPhase.BRAKE
    var external by remember { mutableStateOf<ExternalStageController?>(null) }
    var externalConnected by remember { mutableStateOf(false) }
    DisposableEffect(context,stageSettings) {
        val controller=if(settings.externalDisplay) runCatching { ExternalStageController(context,stageSettings,branding){ externalConnected=it } }.getOrNull() else null
        external=controller
        onDispose { controller?.close();external=null }
    }
    LaunchedEffect(external) {
        val controller=external ?: return@LaunchedEffect
        snapshotFlow {
            ExternalFrame(angle,if(storageError!=null) "REGISTRO NO CONFIRMADO" else if(confirming) "CONFIRMANDO REGISTRO" else if(!running && selectedIndex==null) "ESCENARIO LISTO" else phase.caption(),countdown,selectedIndex,phase==ShowPhase.LAUNCH || phase==ShowPhase.CRUISE || phase==ShowPhase.BRAKE,if(running || selectedIndex!=null) phase.ordinal else -1,
                displayPlan?.kind?.stageLabel() ?: "RULETA",displayPlan?.fixedPrize,
                CinematicMotion.cue(phase,phaseProgress,settings.effects && running,settings.reducedMotion,settings.cameraView==CameraView.CINEMA),
                selectedIndex?.let { displayPlan?.fixedPrizeImageId ?: config.segments.getOrNull(it)?.imageId })
        }.collect { controller.update(it) }
    }
    LaunchedEffect(running,session) {
        if(!running) {
            controls.hostRoundFinished()
            return@LaunchedEffect
        }
        var lastStep=-1
        var lastSound=0L
        while(running) {
            withFrameNanos { }
            session.advance()
            val now=SystemClock.elapsedRealtime()
            if(phase in ShowPhase.LAUNCH..ShowPhase.BRAKE && !settings.reducedMotion && !confirming) {
                val tick=floor(angle/(360f/config.segments.size)).toInt()
                if(lastStep>=0 && tick!=lastStep && now-lastSound>=42 && latestForeground() && focused && settings.sound && !remoteMuted) {
                    audio?.tick(settings.volume/100f,CinematicMotion.tickPitch(phase,phaseProgress))
                    lastSound=now
                }
                lastStep=tick
            }
            if((phase==ShowPhase.INTRO || phase==ShowPhase.REVEAL) && latestForeground() && focused && !remoteMuted && session.takeCue(phase)) {
                if(phase==ShowPhase.REVEAL && settings.sound) audio?.reveal(settings.volume/100f)
                narrator?.announce(phase,settings.mix.narrationVolume)
            }
        }
        controls.hostRoundFinished()
    }
    BackHandler(true) { if(!running) exit() }
    var webDialog by remember { mutableStateOf(false) }
    var webAddress by remember { mutableStateOf("https://ruletea-en-vivo.onrender.com") }
    var webTransport by remember { mutableStateOf<WebStageTransport?>(null) }
    var webStatus by remember { mutableStateOf("") }
    var webBusy by remember { mutableStateOf(false) }
    val webScope=rememberCoroutineScope()
    val webConfig by rememberUpdatedState(config)
    val webAngle by rememberUpdatedState(angle)
    val webRunning by rememberUpdatedState(running)
    val webConfirming by rememberUpdatedState(confirming)
    val webSelected by rememberUpdatedState(selectedIndex)
    val webPhase by rememberUpdatedState(phase)
    val webProgress by rememberUpdatedState(phaseProgress)
    val webPrize by rememberUpdatedState(displayPlan?.fixedPrize)
    val webMode by rememberUpdatedState(displayPlan?.kind?.stageLabel() ?: "RULETA")
    val webAllowed by rememberUpdatedState(allowRemote && inForeground)
    val clipboard=LocalClipboardManager.current
    LaunchedEffect(webTransport,allowRemote,inForeground) {
        val transport=webTransport ?: return@LaunchedEffect
        if(!allowRemote || !inForeground) { webTransport=null;return@LaunchedEffect }
        while(true) {
            val segments=JSONArray()
            webConfig.segments.forEach { segments.put(JSONObject().put("label",it.label).put("color",it.color)) }
            val frame=JSONObject().put("title",webConfig.title).put("segments",segments)
                .put("angle",webAngle.toDouble()).put("running",webRunning).put("confirming",webConfirming)
                .put("selected",webSelected ?: JSONObject.NULL)
                .put("mode",webMode).put("fixedPrize",webPrize ?: JSONObject.NULL)
                .put("phase",webPhase.name).put("phaseProgress",webProgress.toDouble())
            try { transport.publish(frame);webStatus="Conectado" }
            catch(e: CancellationException) { throw e }
            catch(_: WebSessionExpired) {
                if(webTransport===transport) {
                    webTransport=null;webStatus="La sesión terminó o caducó. Inicia otra y comparte el nuevo enlace.";webDialog=true
                }
                return@LaunchedEffect
            }
            catch(_: Exception) { webStatus="Sin conexión; intentando reconectar" }
            delay(500)
        }
    }
    if(webDialog && allowRemote && inForeground) AlertDialog(onDismissRequest={webDialog=false},
        title={Text("Pantalla web en vivo")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("La pantalla mostrará el título y las casillas, incluidos los nombres que escribiste. Comparte el enlace solo con quienes deban verlo.")
            if(webTransport==null) {
                OutlinedTextField(value=webAddress,onValueChange={webAddress=it},label={Text("Dirección HTTPS de Render")},singleLine=true,enabled=!webBusy)
                Text("Puedes cambiar esta dirección si usas otro servicio de Render.",style=MaterialTheme.typography.bodySmall)
            } else {
                webTransport!!.pairingCode?.let { code ->
                    Text("Código para conectar la web",style=MaterialTheme.typography.titleMedium)
                    Text(code,style=MaterialTheme.typography.headlineLarge)
                    Text("Úsalo una vez en la web durante los próximos 2 minutos.",style=MaterialTheme.typography.bodySmall)
                }
                Text("Enlace de visualización:")
                Text(webTransport!!.viewerLink,style=MaterialTheme.typography.bodySmall)
                TextButton(onClick={clipboard.setText(AnnotatedString(webTransport!!.viewerLink))}) { Text("Copiar enlace") }
                Text("El enlace es privado y caduca al detener la sesión o por inactividad.",style=MaterialTheme.typography.bodySmall)
            }
            if(webStatus.isNotBlank()) Text(webStatus,style=MaterialTheme.typography.bodySmall)
        }},confirmButton={
            if(webTransport==null) TextButton(enabled=!webBusy,onClick={webBusy=true;webStatus="Conectando…";webScope.launch {
                try {
                    val created=WebStageTransport.create(webAddress)
                    if(webAllowed) { webTransport=created;webStatus="Conectado" } else created.close()
                }
                catch(e: CancellationException) { throw e }
                catch(_: Exception) { webStatus="No se pudo conectar. Verifica la dirección de Render y la conexión." }
                finally { webBusy=false }
            }}) { Text("Iniciar sesión") }
            else TextButton(onClick={val old=webTransport;webTransport=null;webStatus="Sesión finalizada";webScope.launch { old?.close() }}) { Text("Finalizar sesión") }
        },dismissButton={TextButton(onClick={webDialog=false}) { Text("Cerrar") }})
    var remoteDialog by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf<RemoteHostTransport?>(null) }
    var linkState by remember { mutableStateOf(RemoteLinkState.OFF) }
    var invitationCode by remember { mutableStateOf("") }
    var remoteStatus by remember { mutableStateOf("") }
    var approval by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val remoteAllowed by rememberUpdatedState(allowRemote)
    fun startReservedRound() {
        val person=nextPerson
        nextPerson=null
        if(!session.start(settings.id,latestPlan,person,settings.reducedMotion)) controls.hostRoundFinished()
    }
    fun refreshReady() {
        controls.hostReady(!running && wheelReady && storageError==null && latestForeground() && remoteAllowed && !choosePerson && !chooseWinner &&
            !latestOperationsBusy && latestPlan!=null && latestPlan==displayPlan)
    }
    fun prepareNextWheel() {
        if(running || !latestForeground() || !remoteAllowed || latestOperationsBusy) return
        val plan=latestPlan ?: return
        if(plan==displayPlan) return
        nextPerson=null;wheelReady=false
        session.open(plan)
    }
    fun releaseRemote() {
        controls.hostReleaseRemote()
        remoteMuted=false;remotePaused=false
        approval?.complete(false);approval=null
        invitationCode=""
    }
    fun disconnectRemote() {
        val active=host;host=null
        active?.close()
        releaseRemote()
        linkState=RemoteLinkState.OFF
    }
    DisposableEffect(context,controls) {
        val lifecycle=(context as? LifecycleOwner)?.lifecycle
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) {
                disconnectRemote();remoteDialog=false
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer);disconnectRemote() }
    }
    LaunchedEffect(inForeground,allowRemote) {
        if(!inForeground || !allowRemote) {
            disconnectRemote();remoteDialog=false;choosePerson=false;chooseWinner=false;nextPerson=null
        }
    }
    LaunchedEffect(host) {
        val active=host ?: return@LaunchedEffect
        try {
            active.run(context.applicationContext,{ code ->
                invitationCode=code;linkState=RemoteLinkState.INVITING
            },{
                if(!latestForeground() || !remoteAllowed || host!==active) null else {
                    invitationCode=""
                    val confirmation=CompletableDeferred<Boolean>()
                    approval=confirmation;linkState=RemoteLinkState.APPROVAL;remoteDialog=true
                    val allowed=withTimeoutOrNull(20_000) { confirmation.await() }==true
                    approval=null
                    if(allowed && latestForeground() && remoteAllowed && host===active && !active.closed) controls.approve() else null
                }
            },{
                linkState=RemoteLinkState.CONNECTED;remoteStatus="";remoteDialog=false
            },{ token,request ->
                if(!latestForeground() || !remoteAllowed || host!==active) {
                    releaseRemote()
                    LanStatus(RemoteDecision.NO_SESSION,controls.state())
                } else {
                    refreshReady()
                    val decision=controls.accept(token,request.sequence,request.action)
                    val current=controls.state()
                    val becameMuted=current.muted && !remoteMuted
                    remoteMuted=current.muted;remotePaused=current.paused
                    if(decision==RemoteDecision.ACCEPTED && request.action==RemoteAction.START) startReservedRound()
                    if(becameMuted) { audio?.stop();narrator?.stop() }
                    LanStatus(decision,current)
                }
            })
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { if(host===active) remoteStatus="Conexión cerrada. Comprueba la red o genera otra invitación." }
        finally {
            active.close()
            if(host===active) { host=null;releaseRemote();linkState=RemoteLinkState.OFF }
        }
    }
    if(remoteDialog && allowRemote && inForeground) RemoteHostDialog(linkState,invitationCode,remoteStatus,controls.state(),{
        if(host==null && !running && latestForeground() && remoteAllowed) {
            remoteStatus="";linkState=RemoteLinkState.PREPARING;host=RemoteHostTransport()
        }
    },{approval?.complete(true)},{
        disconnectRemote();remoteStatus="Sesión desconectada";remoteDialog=false
    },{
        if(linkState!=RemoteLinkState.CONNECTED) disconnectRemote()
        remoteDialog=false
    })
    val savedWinner=operations?.winners?.firstOrNull { it.round.roundId==currentRoundId }
    if(choosePerson && !running && allowRemote && inForeground) WinnerEditor("Participante del próximo giro","Opcional: selecciona o escribe un nombre.",people,{choosePerson=false}) {
        nextPerson=it;choosePerson=false
    }
    if(chooseWinner && !running && allowRemote && inForeground && result!=null && currentRoundId!=null) WinnerEditor("Registrar ganador",result,people,{chooseWinner=false}) {
        val id=currentRoundId
        chooseWinner=false
        if(id!=null) assignWinner?.invoke(EventCommand.AssignWinner(id,it))
    }
    val phaseText=if(storageError!=null) "REGISTRO NO CONFIRMADO" else if(confirming) "CONFIRMANDO REGISTRO" else if(!running && result==null) "ESCENARIO LISTO" else phase.caption()
    Box(Modifier.fillMaxSize()) {
        StageBackdrop(settings) { CinematicMotion.cue(phase,phaseProgress,settings.effects && running,settings.reducedMotion,settings.cameraView==CameraView.CINEMA) }
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)) {
            val fontScale=LocalDensity.current.fontScale
            val wide=StageViewport.wide(maxWidth.value.coerceAtLeast(1f),maxHeight.value.coerceAtLeast(1f),fontScale)
            val compact=maxHeight<340.dp || fontScale>=1.4f
            val panelFraction=StageViewport.panelFraction(maxHeight.value.coerceAtLeast(1f),fontScale)
            val wheel: @Composable (Modifier)->Unit = { modifier ->
                Box(modifier,contentAlignment=Alignment.Center) {
                    key(displayPlan) {
                        WheelArtwork(stageSettings,{angle},{spinning},Modifier.fillMaxSize(),{selectedIndex},onReady={wheelReady=it},cue={
                            CinematicMotion.cue(phase,phaseProgress,settings.effects && running,settings.reducedMotion,settings.cameraView==CameraView.CINEMA)
                        })
                    }
                }
            }
            val panel: @Composable (Modifier)->Unit = { modifier ->
                StagePanel(stageSettings,phaseText,phase,running,countdown,result,resultPhoto,
                    compact,{CinematicMotion.cue(phase,phaseProgress,settings.effects && running,settings.reducedMotion,false).reveal},
                    storageError,wheelReady,externalConnected,narrationReady,
                    {
                        refreshReady()
                        if(controls.hostStart()==RemoteDecision.ACCEPTED) startReservedRound()
                    },exit,modifier,branding,remotePaused,
                    if(allowRemote && inForeground && (!running || host!=null)) ({ remoteDialog=true }) else null,
                    if(host!=null) (if(linkState==RemoteLinkState.CONNECTED) "Mando: conectado" else "Mando: emparejando") else null,
                    if(allowRemote && inForeground && displayPlan?.kind==DrawKind.PRIZE) ({ choosePerson=true }) else null,
                    if(allowRemote && inForeground) nextPerson?.alias else null,{nextPerson=null},
                    if(assignWinner!=null && allowRemote && inForeground && result!=null && savedWinner?.round?.status==RoundStatus.REVEALED && savedWinner.participantId==null) ({chooseWinner=true}) else null,
                    if(allowRemote && inForeground) people.firstOrNull { it.id==savedWinner?.participantId }?.alias else null,
                    operationsBusy,if(allowRemote && inForeground) operationsStatus else "",
                    (operations?.winners?.size ?: 0)>=EventOperations.WINNER_LIMIT,
                    modeLabel=displayPlan?.kind?.stageLabel() ?: "RULETA",
                    prizeNote=displayPlan?.fixedPrize,
                    nextStep=if(allowRemote && inForeground && nextPlan!=null && nextPlan!=displayPlan && storageError==null)
                        ({ prepareNextWheel() }) else null,
                    nextStepLabel=if(nextPlan?.kind==DrawKind.MIXED_PRIZE) "Preparar giro del premio" else "Preparar siguiente rueda",
                    startBlocked=nextPlan==null || nextPlan!=displayPlan || !inForeground || !allowRemote,
                    blockedReason=if(!allowRemote && !running) "Vuelve al administrador y desbloquea el acceso para iniciar otra ronda." else if(nextPlan==null && storageError==null && !running)
                        studioDrawBlock(operations,settings.wheel) ?: "No hay una ronda disponible. Revisa el administrador." else null,
                    startLabel=when(displayPlan?.kind) {
                        DrawKind.MIXED_PERSON -> "Girar por participante"
                        DrawKind.MIXED_PRIZE -> "Girar por premio"
                        else -> "Girar ruleta"
                    },resultReference=selectedIndex?.let { face.reference(it) },
                    openWeb=if(allowRemote && inForeground && !running) ({ webDialog=true }) else null,
                    webLabel=if(webTransport!=null) "Pantalla web: conectada" else null)
            }
            if(wide) Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                wheel(Modifier.weight(if(fontScale>=1.4f) 1f else 1.3f).fillMaxHeight())
                panel(Modifier.weight(1f).fillMaxHeight())
            } else Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                wheel(Modifier.weight(1f-panelFraction).fillMaxWidth())
                panel(Modifier.weight(panelFraction).fillMaxWidth())
            }
        }
        if(settings.effects && !settings.reducedMotion && phase==ShowPhase.CELEBRATION && result!=null) StageCelebration(settings,{phaseProgress})
    }
}
