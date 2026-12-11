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
import java.util.UUID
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
internal fun LiveStage(settings: ShowSettings, foreground: ()->Boolean, begin: suspend (ResultEntry)->Boolean, finish: suspend (String)->Boolean, exit: ()->Unit, branding: pe.ruletea.engine.EventBranding=pe.ruletea.engine.EventBranding(),allowRemote: Boolean=false,people: List<FreeParticipant> = emptyList(),
    beginFor: (suspend (ResultEntry,FreeParticipant?)->Boolean)?=null,assignWinner: ((EventCommand.AssignWinner)->Unit)?=null,operations: EventOperations?=null,operationsBusy: Boolean=false,operationsStatus: String="") {
    val nextPlan=remember(operations,settings.wheel) {
        (operations ?: EventOperations(settings.id)).drawPlan(settings.wheel)
    }
    val latestPlan by rememberUpdatedState(nextPlan)
    var displayPlan by remember(settings.id) { mutableStateOf(nextPlan) }
    val stageSettings=settings.copy(wheel=displayPlan?.wheel ?: settings.wheel)
    val config=stageSettings.wheel
    val theme=settings.theme
    val context=LocalContext.current
    val latestBegin by rememberUpdatedState(begin)
    val latestBeginFor by rememberUpdatedState(beginFor)
    val latestOperations by rememberUpdatedState(operations)
    val latestOperationsBusy by rememberUpdatedState(operationsBusy)
    var nextPerson by remember { mutableStateOf<FreeParticipant?>(null) }
    var roundPerson by remember { mutableStateOf<FreeParticipant?>(null) }
    var currentRoundId by remember { mutableStateOf<String?>(null) }
    var choosePerson by remember { mutableStateOf(false) }
    var chooseWinner by remember { mutableStateOf(false) }
    val latestFinish by rememberUpdatedState(finish)
    val latestForeground by rememberUpdatedState(foreground)
    val prepare=remember { PrepareRound() }
    val controls=remember(settings.id) { RemoteSessionGate { SystemClock.elapsedRealtime() } }
    DisposableEffect(controls) { onDispose { controls.hostReset() } }
    val timeline=remember(config.durationSeconds) { PresentationTimeline(ShowTiming.of(config.durationSeconds)) }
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
    var confirming by remember { mutableStateOf(false) }
    var angle by remember { mutableFloatStateOf(0f) }
    var phaseProgress by remember { mutableFloatStateOf(0f) }
    var running by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(ShowPhase.COMPLETE) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var storageError by remember { mutableStateOf<String?>(null) }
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
                CinematicMotion.cue(phase,phaseProgress,settings.effects && running,settings.reducedMotion,settings.cameraView==CameraView.CINEMA))
        }.collect { controller.update(it) }
    }
    LaunchedEffect(round) {
        if(round==0) return@LaunchedEffect
        try {
            val plan=displayPlan
            if(plan==null || plan!=latestPlan) {
                storageError="La configuración cambió. Vuelve al administrador."
                return@LaunchedEffect
            }
            val id=UUID.randomUUID().toString()
            currentRoundId=id
            val prepared=prepare.execute(plan.wheel,settings.id,id,System.currentTimeMillis())
            val selected=prepared.selectedIndex
            // The rendered name is never written into the unencrypted journal.
            val record=prepared.record.copy(label=plan.options[selected].recordLabel)
            storageError=null
            selectedIndex=null
            countdown=0
            phase=ShowPhase.INTRO
            val saved=latestBeginFor?.invoke(record,if(plan.automatic) null else roundPerson)
                ?: if(plan.automatic) false else latestBegin(record)
            if(!saved) {
                storageError="No se pudo guardar la ronda. Vuelve al administrador."
                phase=ShowPhase.COMPLETE
                running=false
                return@LaunchedEffect
            }
            phaseProgress=0f
            if(focused && latestForeground() && !remoteMuted) narrator?.announce(ShowPhase.INTRO,settings.mix.narrationVolume)
            val initial=angle
            val target=WheelEngine.targetAngle(initial,config.segments.size,selected)
            var start=SystemClock.elapsedRealtime()
            var revealed=false
            var lastStep=-1
            var lastSound=0L
            while(true) {
                withFrameNanos { }
                val now=SystemClock.elapsedRealtime()
                val frame=timeline.frame(now-start)
                val inSpin=frame.phase==ShowPhase.LAUNCH || frame.phase==ShowPhase.CRUISE || frame.phase==ShowPhase.BRAKE
                if(revealed || frame.phase.ordinal<ShowPhase.REVEAL.ordinal) {
                    phase=frame.phase
                    countdown=frame.introSecondsLeft
                    phaseProgress=frame.phaseProgress
                }
                if(inSpin && !settings.reducedMotion) {
                    val timing=timeline.timing
                    val fraction=CinematicMotion.distance(frame.spinProgress,timing.launch.toFloat()/timing.spin,timing.cruise.toFloat()/timing.spin)
                    angle=initial+(target-initial)*fraction
                    val tick=floor(angle/(360f/config.segments.size)).toInt()
                    if(lastStep>=0 && tick!=lastStep && now-lastSound>=42 && latestForeground() && focused && settings.sound && !remoteMuted) {
                        audio?.tick(settings.volume/100f,CinematicMotion.tickPitch(frame.phase,frame.phaseProgress))
                        lastSound=now
                    }
                    lastStep=tick
                }
                if(frame.phase.ordinal>=ShowPhase.REVEAL.ordinal && !revealed) {
                    confirming=true
                    val persisted=latestFinish(id)
                    confirming=false
                    if(!persisted) {
                        storageError="No se pudo confirmar el cierre de la ronda. Vuelve al administrador."
                        angle=initial%360f
                        phase=ShowPhase.COMPLETE
                        countdown=0
                        running=false
                        return@LaunchedEffect
                    }
                    angle=target%360f
                    selectedIndex=selected
                    revealed=true
                    // A slow durable write must not consume the visual result interval.
                    start=SystemClock.elapsedRealtime()-timeline.timing.intro-timeline.timing.spin
                    phase=ShowPhase.REVEAL
                    countdown=0
                    phaseProgress=0f
                    if(latestForeground() && focused && !remoteMuted) {
                        if(settings.sound) audio?.reveal(settings.volume/100f)
                        narrator?.announce(ShowPhase.REVEAL,settings.mix.narrationVolume)
                    }
                    continue
                }
                if(frame.phase==ShowPhase.COMPLETE) break
            }
        } finally {
            controls.hostRoundFinished()
            running=false
        }
    }
    BackHandler(true) { if(!running) exit() }
    var remoteDialog by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf<RemoteHostTransport?>(null) }
    var linkState by remember { mutableStateOf(RemoteLinkState.OFF) }
    var invitationCode by remember { mutableStateOf("") }
    var remoteStatus by remember { mutableStateOf("") }
    var approval by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val remoteAllowed by rememberUpdatedState(allowRemote)
    fun startReservedRound() {
        roundPerson=nextPerson;nextPerson=null;currentRoundId=null
        selectedIndex=null;phase=ShowPhase.INTRO;countdown=0;phaseProgress=0f;running=true;round++
    }
    fun refreshReady() {
        controls.hostReady(wheelReady && storageError==null && latestForeground() && !choosePerson && !chooseWinner &&
            !latestOperationsBusy && latestPlan!=null && latestPlan==displayPlan)
    }
    fun prepareNextWheel() {
        if(running || !latestForeground() || !remoteAllowed || latestOperationsBusy) return
        val plan=latestPlan ?: return
        if(plan==displayPlan) return
        selectedIndex=null;currentRoundId=null;nextPerson=null;roundPerson=null
        phase=ShowPhase.COMPLETE;countdown=0;phaseProgress=0f;angle=0f
        wheelReady=false;displayPlan=plan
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
            val wide=maxWidth.value/maxHeight.value.coerceAtLeast(1f)>=1.15f
            val compact=maxHeight<340.dp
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
                StagePanel(stageSettings,phaseText,phase,running,countdown,result,selectedIndex?.let { config.segments[it].imageId },
                    compact,{CinematicMotion.cue(phase,phaseProgress,settings.effects && running,settings.reducedMotion,false).reveal},
                    storageError,wheelReady,externalConnected,narrationReady,
                    {
                        refreshReady()
                        if(controls.hostStart()==RemoteDecision.ACCEPTED) startReservedRound()
                    },exit,modifier,branding,remotePaused,
                    if(allowRemote && inForeground && (!running || host!=null)) ({ remoteDialog=true }) else null,
                    if(host!=null) (if(linkState==RemoteLinkState.CONNECTED) "Mando: conectado" else "Mando: emparejando") else null,
                    if(beginFor!=null && allowRemote && inForeground && displayPlan?.kind==DrawKind.PRIZE) ({ choosePerson=true }) else null,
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
                    startBlocked=nextPlan==null || nextPlan!=displayPlan || !inForeground,
                    blockedReason=if(nextPlan==null && storageError==null && !running)
                        "No hay una ronda disponible. Revisa participantes, premio y límite en el administrador." else null,
                    startLabel=when(displayPlan?.kind) {
                        DrawKind.MIXED_PERSON -> "Girar por participante"
                        DrawKind.MIXED_PRIZE -> "Girar por premio"
                        else -> "Girar ruleta"
                    })
            }
            if(wide) Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                wheel(Modifier.weight(1.52f).fillMaxHeight())
                panel(Modifier.weight(1f).fillMaxHeight())
            } else Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                wheel(Modifier.weight(1f).fillMaxWidth())
                panel(Modifier.weight(1.05f).fillMaxWidth())
            }
        }
        if(settings.effects && !settings.reducedMotion && phase==ShowPhase.CELEBRATION) StageConfetti(theme,{phaseProgress})
    }
}

@Composable
internal fun StagePanel(settings: ShowSettings,phaseText: String,phase: ShowPhase,running: Boolean,countdown: Int,
    result: String?,imageId: String?,compact: Boolean,progress: ()->Float,error: String?,wheelReady: Boolean,
    externalConnected: Boolean,narrationReady: Boolean,start: ()->Unit,exit: ()->Unit,modifier: Modifier=Modifier,branding: pe.ruletea.engine.EventBranding=pe.ruletea.engine.EventBranding(),
    startsPaused: Boolean=false,openRemote: (()->Unit)?=null,remoteLabel: String?=null,
    choosePerson: (()->Unit)?=null,nextAlias: String?=null,clearPerson: ()->Unit={},
    chooseWinner: (()->Unit)?=null,winnerAlias: String?=null,operationsBusy: Boolean=false,operationsStatus: String="",archiveFull: Boolean=false,
    modeLabel: String="RULETA DE PREMIOS",prizeNote: String?=null,nextStep: (()->Unit)?=null,
    nextStepLabel: String="Preparar siguiente rueda",startBlocked: Boolean=false,blockedReason: String?=null,startLabel: String="Girar ruleta") {
    val accent=Color(settings.theme.accent)
    val text=Color(0xFFF4F5F7)
    Surface(modifier,shape=RoundedCornerShape(20.dp),color=Color(0xD90C1119),border=BorderStroke(1.dp,accent.copy(alpha=.25f))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewport=maxHeight
            val pad=if(compact) 8.dp else 14.dp
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min=viewport).padding(pad),
                verticalArrangement=Arrangement.spacedBy(if(compact) 5.dp else 9.dp,Alignment.CenterVertically),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Text("RULETEA.PE  /  EN VIVO",color=accent,style=MaterialTheme.typography.labelMedium)
                if(branding.logoId!=null) AssetThumbnail(branding.logoId,Modifier.fillMaxWidth().height(if(compact) 30.dp else 48.dp))
                if(branding.organizer.isNotBlank()) Text(branding.organizer,color=text,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
                if(branding.sponsor.isNotBlank()) Text("Patrocina: "+branding.sponsor,color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(settings.wheel.title,color=text,style=if(compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    textAlign=TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis,modifier=Modifier.semantics { heading() })
                Text(modeLabel,color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall)
                if(prizeNote!=null) Text("Premio: "+prizeNote,color=accent,textAlign=TextAlign.Center,style=MaterialTheme.typography.bodySmall)
                HorizontalDivider(color=accent.copy(alpha=.20f))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                    repeat(6) { step ->
                        val completed=(running || result!=null) && phase.ordinal>=step
                        Box(Modifier.weight(1f).height(3.dp).background(if(completed) accent else accent.copy(alpha=.17f),RoundedCornerShape(3.dp)))
                    }
                }
                Text(phaseText,color=accent,style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center,
                    modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                if(!running && result==null && branding.welcome.isNotBlank()) Text(branding.welcome,color=text,style=MaterialTheme.typography.bodyMedium,textAlign=TextAlign.Center)
                if(countdown>0) Text(countdown.toString().padStart(2,'0'),color=accent,
                    style=if(compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium)
                if(result!=null) ResultPresentation(settings,result,imageId,compact,progress)
                if(openRemote!=null) TextButton(onClick=openRemote,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-remote")) { Text(remoteLabel ?: "Control remoto local") }
                if(!running) {
                    if(winnerAlias!=null) Text("Ganador: "+winnerAlias,color=text,style=MaterialTheme.typography.bodyMedium)
                    if(chooseWinner!=null) OutlinedButton(onClick=chooseWinner,enabled=!operationsBusy,modifier=Modifier.fillMaxWidth().testTag("stage-assign-winner")) { Text("Registrar ganador") }
                    if(choosePerson!=null) {
                        OutlinedButton(onClick=choosePerson,enabled=!operationsBusy && !archiveFull,modifier=Modifier.fillMaxWidth().testTag("stage-choose-person")) { Text(nextAlias?.let { "Próximo giro: "+it } ?: "Elegir participante (opcional)") }
                        if(nextAlias!=null) TextButton(onClick=clearPerson) { Text("Quitar participante") }
                    }
                    if(archiveFull) Text("Límite de resultados alcanzado. Consulta el resumen.",color=accent)
                    if(operationsStatus.isNotBlank()) Text(operationsStatus,color=text,style=MaterialTheme.typography.bodySmall)
                    if(startsPaused) Text("Nuevos giros en pausa",color=accent,style=MaterialTheme.typography.bodySmall)
                    error?.let { Text(it,color=Color(0xFFFFB4AB),style=MaterialTheme.typography.bodySmall,textAlign=TextAlign.Center) }
                    if(settings.externalDisplay) Text(if(externalConnected) "Pantalla externa conectada" else "Sin pantalla externa compatible",
                        color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center)
                    if(settings.mix.narration && !narrationReady) Text("Voz local española no disponible o en preparación",
                        color=text.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center)
                    if(blockedReason!=null) Text(blockedReason,color=accent,style=MaterialTheme.typography.bodySmall)
                    if(nextStep!=null) Button(onClick=nextStep,enabled=!operationsBusy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-next-wheel")) { Text(nextStepLabel,textAlign=TextAlign.Center) }
                    else Button(onClick=start,enabled=error==null && wheelReady && !startsPaused && !operationsBusy && !archiveFull && !startBlocked,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-start"),
                        contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp)) { Text(startLabel,textAlign=TextAlign.Center) }
                    OutlinedButton(onClick=exit,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("stage-exit"),
                        contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp)) { Text("Volver al administrador",textAlign=TextAlign.Center) }
                }
            }
        }
    }
}

@Composable
private fun ResultPresentation(settings: ShowSettings, result: String, imageId: String?, compact: Boolean, progress: ()->Float) {
    val accent=Color(settings.theme.accent)
    Surface(color=Color(settings.theme.dark).copy(alpha=0.95f),shape=RoundedCornerShape(16.dp),
        border=BorderStroke(1.dp,accent.copy(alpha=.65f)),modifier=Modifier.fillMaxWidth().padding(top=4.dp).graphicsLayer {
            val p=if(settings.reducedMotion || !settings.effects) 1f else progress().coerceIn(0f,1f)
            alpha=.70f+.30f*p;scaleX=.96f+.04f*p;scaleY=scaleX
        }) {
        Column(Modifier.padding(if(compact) 6.dp else 12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("RESULTADO CONFIRMADO",color=accent,style=MaterialTheme.typography.labelSmall,modifier=Modifier.testTag("stage-confirmed"))
            if(imageId!=null) AssetThumbnail(imageId,Modifier.fillMaxWidth().height(if(compact) 42.dp else 68.dp))
            else if(!compact && settings.revealStyle!=RevealStyle.CLASSIC) {
                Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                    val p=if(settings.reducedMotion || !settings.effects) 1f else progress().coerceIn(0f,1f)
                    val c=Offset(size.width/2,size.height/2)
                    val r=min(size.width,size.height)*0.45f
                    when(settings.revealStyle) {
                        RevealStyle.GIFT -> {
                            val top=Offset(c.x-r,c.y-r*0.1f)
                            drawRoundRect(Color(settings.theme.colors[1]),top,Size(r*2,r*0.95f),CornerRadius(r*0.09f))
                            drawRect(accent,Offset(c.x-r*0.14f,top.y),Size(r*0.28f,r*0.95f))
                            val y=c.y-r*0.42f-p*r*0.48f
                            drawRoundRect(accent,Offset(c.x-r*1.08f,y),Size(r*2.16f,r*0.28f),CornerRadius(r*0.08f))
                            drawCircle(accent,r*0.16f,Offset(c.x-r*0.2f,y-r*0.05f),style=Stroke(2f))
                            drawCircle(accent,r*0.16f,Offset(c.x+r*0.2f,y-r*0.05f),style=Stroke(2f))
                        }
                        RevealStyle.SPOTLIGHT -> {
                            drawCircle(accent.copy(alpha=0.10f),r*(0.8f+p*0.18f),c)
                            drawCircle(accent,r*0.75f,c,style=Stroke(2f))
                            val star=Path().apply {
                                for(i in 0..9) {
                                    val a=i*PI/5-PI/2
                                    val rr=if(i%2==0) r*0.53f else r*0.23f
                                    val x=c.x+rr*cos(a).toFloat()
                                    val y=c.y+rr*sin(a).toFloat()
                                    if(i==0) moveTo(x,y) else lineTo(x,y)
                                }
                                close()
                            }
                            drawPath(star,accent)
                        }
                        RevealStyle.CLASSIC -> Unit
                    }
                }
            }
            Text(result,style=if(compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,color=accent,textAlign=TextAlign.Center,maxLines=4,overflow=TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StageConfetti(theme: StageTheme, progress: ()->Float) {
    Canvas(Modifier.fillMaxSize()) {
        val p=progress().coerceIn(0f,1f)
        repeat(48) { i ->
            val x=size.width*((i*43%97)/97f)
            val y=size.height*((p*(1.2f+(i%7)*0.1f)+(i*19%100)/100f)%1f)
            val color=Color(theme.colors[i%theme.colors.size]).copy(alpha=(1f-p)*0.65f)
            drawLine(color,Offset(x,y),Offset(x+6f,y+10f),strokeWidth=4f)
        }
    }
}
