package pe.ruletea.app

import android.os.Bundle
import pe.ruletea.engine.EventBranding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Android host: authentication session, activity-result launchers and window policy. */
class MainActivity : ComponentActivity() {
    private val studio: StudioViewModel by viewModels()
    private var unlocked by mutableStateOf(false)
    private var stageForeground by mutableStateOf(false)

    override fun onResume() { super.onResume();stageForeground=true }
    override fun onPause() { stageForeground=false;super.onPause() }

    override fun onStop() {
        super.onStop()
        if(!isChangingConfigurations) {
            unlocked=false
            studio.consumeOpenRequest()
            studio.cancelRestoreReview()
        }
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
        if(savedInstanceState!=null && studio.state.value.library!=null) studio.recoverJournal()
        setContent {
            val state by studio.state.collectAsState()
            var stage by remember { mutableStateOf(false) }
            var managing by remember { mutableStateOf(false) }
            var managerTab by remember { mutableStateOf(OpsTab.GIFTS) }
            var remoteMode by remember { mutableStateOf(false) }
            val library=state.library
            val exporter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { studio.receiveExport(it) }
            val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { studio.receiveImage(it) }
            val backupWriter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { studio.receiveBackup(it) }
            val backupReader=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { studio.receiveBackup(it) }
            val secureWriter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { studio.receiveSecureBackup(it) }
            val secureReader=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { studio.receiveSecureBackup(it) }
            val eventPhoto=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { studio.receiveEventPhoto(it) }
            val eventReport=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { studio.receiveEventReport(it) }
            LaunchedEffect(state.openRequested) {
                if(state.openRequested) {
                    if(unlocked && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) stage=true
                    studio.consumeOpenRequest()
                }
            }
            LaunchedEffect(stage) { immersive(stage) }
            if(library==null) {
                StudioTheme {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            if(!state.startupFailed) { StudioMark(Modifier.size(72.dp));Spacer(Modifier.height(20.dp));CircularProgressIndicator();Spacer(Modifier.height(12.dp));Text("Preparando tu estudio") }
                            else Text("No se pudo abrir el almacenamiento local protegido. No se restablecieron los datos. Revisa el dispositivo y reinicia la aplicación.")
                        }
                    }
                }
            } else {
                val settings=library.active
                val theme=settings.theme
                MaterialTheme(colorScheme=if(stage) darkColorScheme(primary=Color(theme.accent),background=Color(theme.dark),surface=Color(theme.light),onPrimary=Color(0xFF30200C)) else StudioColors,typography=if(stage) Typography() else StudioTokens.typography,shapes=if(stage) Shapes() else StudioTokens.shapes) {
                    BackHandler(stage) { }
                    if(stage) LiveStage(settings,{stageForeground},studio::beginRound,studio::finishRound,{
                        unlocked=false;stage=false;studio.recoverJournal()
                    },state.operations?.branding ?: EventBranding(),allowRemote=unlocked && stageForeground,
                        people=state.operations?.participants.orEmpty(),beginFor=studio::beginRoundFor,
                        assignWinner={studio.eventCommand(it)},operations=state.operations,
                        operationsBusy=state.operationsBusy,operationsStatus=state.operationsStatus)
                    else if(state.imageBusy || state.backupBusy) Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            CircularProgressIndicator();Spacer(Modifier.height(16.dp));Text("Procesando almacenamiento")
                        }
                    }
                    else if(!unlocked) PinScreen(studio.pins) { unlocked=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
                    else if(state.backupReview!=null) Surface(Modifier.fillMaxSize()) {
                        RestoreHistoryDialog(checkNotNull(state.backupReview),studio::cancelRestoreReview,studio::confirmRestoreReview)
                    }
                    else if(remoteMode) RemoteClientScreen(stageForeground) { remoteMode=false }
                    else if(managing && state.operations!=null) EventOperationsScreen(settings,checkNotNull(state.operations),state.history,state.operationsBusy,state.operationsStatus,studio::eventCommand,{ giftId ->
                        if(studio.prepareEventPhoto(giftId)) {
                            unlocked=false
                            try { eventPhoto.launch("image/*") } catch(_: Exception) { studio.receiveEventPhoto(null) }
                        }
                    },{
                        if(studio.prepareEventReport()) {
                            unlocked=false
                            try { eventReport.launch("ruletea-reporte-evento.csv") } catch(_: Exception) { studio.receiveEventReport(null) }
                        }
                    },{managing=false},initialTab=managerTab)
                    else AdminScreen(library,state.history,studio.pins,{studio.save(it)}, {studio.save(it,openAfter=true)}, {unlocked=false}, {data ->
                        studio.prepareExport(data)
                        try { exporter.launch("ruletea-historial.csv") } catch(_: Exception) { studio.receiveExport(null) }
                    },state.exportStatus,{ index ->
                        if(studio.prepareImage(index)) {
                            unlocked=false
                            try { imagePicker.launch("image/*") } catch(_: Exception) { studio.cancelImage("No hay selector de imágenes disponible") }
                        }
                    },state.imageStatus,studio::cleanupImages,state.journalStatus,state.page,studio::navigate,state.saveBusy,state.saveStatus,
                        state.draft,state.draftStatus,studio::updateDraft,state.backupStatus,{restore ->
                            if(studio.prepareBackup(restore)) {
                                unlocked=false
                                try {
                                    if(restore) backupReader.launch("application/json")
                                    else backupWriter.launch("ruletea-eventos.json")
                                } catch(_: Exception) { studio.cancelBackup() }
                            }
                        },manage={managerTab=OpsTab.GIFTS;managing=true},eventClosed=state.operations?.closed==true,operationsExist=state.operations?.hasData==true,
                        secureBackup={restore,password ->
                            if(studio.prepareSecureBackup(restore,password)) {
                                unlocked=false
                                try {
                                    if(restore) secureReader.launch("*/*")
                                    else secureWriter.launch("ruletea-evento.rtb")
                                } catch(_: Exception) { studio.receiveSecureBackup(null) }
                            }
                        },remoteClient={remoteMode=true},operations=state.operations,openManager={tab -> managerTab=tab;managing=true})
                }
            }
        }
    }
}
