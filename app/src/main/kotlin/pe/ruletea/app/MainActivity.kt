package pe.ruletea.app

import android.os.Bundle
import android.os.SystemClock
import android.app.KeyguardManager
import pe.ruletea.engine.EventBranding
import pe.ruletea.engine.SetupStep
import pe.ruletea.engine.setupIssue
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Android host: authentication session, activity-result launchers and window policy. */
class MainActivity : ComponentActivity() {
    private val studio: StudioViewModel by viewModels()
    private var unlocked: Boolean
        get()=studio.adminUnlocked
        set(value) { studio.adminUnlocked=value }
    private fun deviceUnlocked(): Boolean = !(getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked
    private fun pickerResult(kind: String): Boolean {
        val granted=studio.pickerGate.complete(kind,SystemClock.elapsedRealtime(),lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),deviceUnlocked())
        unlocked=granted && !studio.state.value.storageFailed
        return unlocked
    }
    private fun launchPicker(kind: String,launch: ()->Unit,failed: ()->Unit) {
        if(!studio.pickerGate.begin(kind,SystemClock.elapsedRealtime(),unlocked)) { failed();return }
        // Revoke access before dispatch, including a picker that uses a floating window.
        unlocked=false
        try { launch() } catch(_: Exception) {
            pickerResult(kind)
            failed()
        }
    }
    private var stageForeground by mutableStateOf(false)

    override fun onResume() {
        super.onResume();stageForeground=true
        // ActivityResultRegistry delivers matching results on STARTED. An ordinary return without a result cannot unlock.
        studio.pickerGate.cancel()
        if(!deviceUnlocked()) unlocked=false
    }
    override fun onPause() { stageForeground=false;super.onPause() }

    override fun onStop() {
        super.onStop()
        if(!isChangingConfigurations) {
            unlocked=false
            if(!deviceUnlocked()) studio.pickerGate.cancel()
            studio.consumeOpenRequest()
            studio.cancelRestoreReview()
        }
    }
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        StageAssets.trimMemory(level)
    }
    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        StageAssets.clear()
    }
    private fun immersive(active: Boolean) {
        requestedOrientation=if(active) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val controller=WindowCompat.getInsetsController(window,window.decorView)
        controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if(active) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window,false)
        window.statusBarColor=android.graphics.Color.TRANSPARENT
        window.navigationBarColor=android.graphics.Color.TRANSPARENT
        WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars=false
            isAppearanceLightNavigationBars=false
        }
        // A new Activity must never resume a previously interrupted stage without recovery.
        if(savedInstanceState!=null && studio.state.value.library!=null && !studio.stageOpen) studio.recoverJournal()
        setContent {
            val state by studio.state.collectAsState()
            val stage=studio.stageOpen
            var managing by rememberSaveable { mutableStateOf(false) }
            var managerTab by rememberSaveable { mutableStateOf(OpsTab.GIFTS) }
            var remoteMode by rememberSaveable { mutableStateOf(false) }
            var guide by rememberSaveable { mutableStateOf<SetupStep?>(null) }
            var guideEditing by rememberSaveable { mutableStateOf(false) }
            var guideEditPage by rememberSaveable { mutableStateOf(StudioPage.WHEEL) }
            var guideEventId by rememberSaveable { mutableStateOf<String?>(null) }
            fun goToGuide(step: SetupStep) {
                guide=step;guideEditing=false;guideEventId=state.library?.activeId
                managing=step!=SetupStep.REVIEW
                managerTab=when(step) { SetupStep.MODE -> OpsTab.MODE; SetupStep.PRIZES -> OpsTab.GIFTS; SetupStep.PEOPLE -> OpsTab.PEOPLE; SetupStep.REVIEW -> OpsTab.MODE }
            }
            fun leaveGuide() { guide=null;guideEditing=false;guideEventId=null;managing=false;studio.navigate(StudioPage.HOME) }
            fun guideBack() {
                val step=guide
                if(step==null || step==SetupStep.MODE) leaveGuide()
                else goToGuide(SetupStep.entries[step.ordinal-1])
            }
            fun editInGuide(page: StudioPage) { guideEditing=true;guideEditPage=page;managing=false;studio.navigate(page) }
            val library=state.library
            LaunchedEffect(library?.activeId) { if(guide!=null && library!=null && guideEventId!=library.activeId) leaveGuide() }
            LaunchedEffect(state.backupStatus) {
                if(state.backupStatus.startsWith("Evento archivado:")) { leaveGuide();remoteMode=false }
            }
            val exporter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { studio.receiveExport(if(pickerResult("history-export")) it else null) }
            val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { studio.receiveImage(if(pickerResult("wheel-image")) it else null) }
            val backupWriter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { studio.receiveBackup(if(pickerResult("config-write")) it else null) }
            val backupReader=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { studio.receiveBackup(if(pickerResult("config-read")) it else null) }
            val secureWriter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { studio.receiveSecureBackup(if(pickerResult("secure-write")) it else null) }
            val secureReader=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { studio.receiveSecureBackup(if(pickerResult("secure-read")) it else null) }
            val archiveWriter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { studio.receiveSecureBackup(if(pickerResult("archive-write")) it else null) }
            val archiveEvent: (CharArray)->Unit={ password ->
                if(studio.prepareArchive(password)) launchPicker("archive-write",{archiveWriter.launch("ruletea-evento-archivado.rtb")},{studio.receiveSecureBackup(null)})
            }
            val eventPhoto=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { studio.receiveEventPhoto(if(pickerResult("event-image")) it else null) }
            val eventReport=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { studio.receiveEventReport(if(pickerResult("event-report")) it else null) }
            LaunchedEffect(state.openRequested) {
                if(state.openRequested) {
                    if(unlocked && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && studio.openStage()) leaveGuide()
                    studio.consumeOpenRequest()
                }
            }
            LaunchedEffect(stage) { immersive(stage) }
            if(library==null || state.storageFailed) {
                StudioTheme {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            when {
                                state.storageFailed -> {
                                    Text("Almacenamiento no confirmado",style=MaterialTheme.typography.titleLarge)
                                    Text("Se bloqueó la gestión para proteger tus registros. Libera espacio si es necesario, cierra la aplicación por completo y vuelve a abrirla. No borres sus datos.")
                                    Button(onClick={finish()},modifier=Modifier.heightIn(min=48.dp)) { Text("Cerrar ventana") }
                                }
                                state.sessionOccupied -> {
                                    Text("Ruletea ya está abierta en otra ventana.",style=MaterialTheme.typography.titleLarge)
                                    Text("Regresa a la ventana original para terminar el sorteo. Esta ventana no recuperará ni modificará las rondas.")
                                    Button(onClick={finish()},modifier=Modifier.heightIn(min=48.dp)) { Text("Cerrar esta ventana") }
                                }
                                !state.startupFailed -> { StudioMark(Modifier.size(72.dp));Spacer(Modifier.height(20.dp));CircularProgressIndicator();Spacer(Modifier.height(12.dp));Text("Preparando tu estudio") }
                                else -> Text("No se pudo abrir el almacenamiento local protegido. No se restablecieron los datos. Revisa el dispositivo y reinicia la aplicación.")
                            }
                        }
                    }
                }
            } else {
                val settings=library.active
                val theme=settings.theme
                MaterialTheme(colorScheme=if(stage) darkColorScheme(primary=Color(theme.accent),background=Color(theme.dark),surface=Color(theme.light),onPrimary=Color(0xFF30200C)) else StudioColors,typography=if(stage) Typography() else StudioTokens.typography,shapes=if(stage) Shapes() else StudioTokens.shapes) {
                    BackHandler(stage) { }
                    if(stage) LiveStage(settings,{stageForeground},studio.stageSession,studio::closeStage,
                        state.operations?.branding ?: EventBranding(),allowRemote=unlocked && stageForeground,
                        people=state.operations?.participants.orEmpty(),
                        assignWinner={studio.eventCommand(it)},operations=state.operations,
                        operationsBusy=state.operationsBusy,operationsStatus=state.operationsStatus)
                    else if(state.imageBusy || state.backupBusy) Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().safeDrawingPadding(),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            CircularProgressIndicator();Spacer(Modifier.height(16.dp));Text("Procesando almacenamiento")
                        }
                    }
                    else if(!unlocked) PinScreen(studio.pins) { unlocked=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && deviceUnlocked() && !studio.state.value.storageFailed }
                    else if(state.backupReview!=null) Surface(Modifier.fillMaxSize()) {
                        RestoreHistoryDialog(checkNotNull(state.backupReview),studio::cancelRestoreReview,studio::confirmRestoreReview)
                    }
                    else if(remoteMode) RemoteClientScreen(stageForeground) { remoteMode=false }
                    else if(guide==SetupStep.REVIEW && !guideEditing && state.operations!=null) SetupReview(settings,checkNotNull(state.operations),state.journalStatus,state.saveBusy || state.operationsBusy,::guideBack,::goToGuide,{editInGuide(StudioPage.SETTINGS)},{studio.save(library,openAfter=true)},draftPending=state.draft!=null,saveStatus=state.saveStatus)
                    else if(managing && state.operations!=null) EventOperationsScreen(settings,checkNotNull(state.operations),state.history,state.operationsBusy,state.operationsStatus,studio::eventCommand,{ giftId ->
                        if(studio.prepareEventPhoto(giftId)) {
                            launchPicker("event-image",{eventPhoto.launch(arrayOf("image/*"))},{studio.receiveEventPhoto(null)})
                        }
                    },{
                        if(studio.prepareEventReport()) {
                            launchPicker("event-report",{eventReport.launch("ruletea-reporte-evento.csv")},{studio.receiveEventReport(null)})
                        }
                    },{if(guide!=null) guideBack() else managing=false},initialTab=managerTab,guideStep=guide,
                        guideNext={guide?.let { step -> if(step!=SetupStep.REVIEW && !state.operationsBusy && state.operations?.setupIssue(step,settings.wheel)==null) goToGuide(SetupStep.entries[step.ordinal+1]) }},
                        editCasillas=if(guide==SetupStep.PRIZES) ({editInGuide(StudioPage.WHEEL)}) else null,
                        chooseMode=if(guide==SetupStep.PRIZES) ({goToGuide(SetupStep.MODE)}) else null,operationRevision=state.operationRevision,archive=archiveEvent,archiveStatus=state.backupStatus)
                    else AdminScreen(library,state.history,studio.pins,{studio.save(it)}, {studio.save(it,openAfter=true)}, {unlocked=false;studio.pickerGate.cancel()}, {data ->
                        if(studio.prepareExport(data)) launchPicker("history-export",{exporter.launch("ruletea-historial.csv")},{studio.receiveExport(null)})
                    },state.exportStatus,{ index ->
                        if(studio.prepareImage(index)) {
                            launchPicker("wheel-image",{imagePicker.launch(arrayOf("image/*"))},{studio.cancelImage("No hay selector de imágenes disponible")})
                        }
                    },state.imageStatus,studio::cleanupImages,state.journalStatus,if(guideEditing) guideEditPage else state.page,studio::navigate,state.saveBusy,state.saveStatus,
                        state.draft,state.draftStatus,studio::updateDraft,state.backupStatus,{restore ->
                            if(studio.prepareBackup(restore)) {
                                launchPicker(if(restore) "config-read" else "config-write",{
                                    if(restore) backupReader.launch(arrayOf("application/json"))
                                    else backupWriter.launch("ruletea-eventos.json")
                                },{studio.cancelBackup()})
                            }
                        },manage={managerTab=OpsTab.GIFTS;managing=true},eventClosed=state.operations?.closed==true,operationsExist=state.operations?.hasData==true,
                        secureBackup={restore,password ->
                            if(studio.prepareSecureBackup(restore,password)) {
                                launchPicker(if(restore) "secure-read" else "secure-write",{
                                    if(restore) secureReader.launch(arrayOf("*/*"))
                                    else secureWriter.launch("ruletea-evento.rtb")
                                },{studio.receiveSecureBackup(null)})
                            }
                        },remoteClient={remoteMode=true},operations=state.operations,openManager={tab -> guide=null;guideEditing=false;managerTab=tab;managing=true},
                        configure={goToGuide(SetupStep.MODE)},returnToGuide=if(guideEditing) ({guide?.let { goToGuide(it) }}) else null,archive=archiveEvent)
                }
            }
        }
    }
}
