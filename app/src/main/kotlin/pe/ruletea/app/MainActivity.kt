package pe.ruletea.app

import android.os.Bundle
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.ruletea.engine.Csv
import java.time.Instant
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
import pe.ruletea.engine.Segment

private data class BootState(val library: EventLibrary,val history: List<ResultEntry>,val recovered: Boolean)

private data class ImageTarget(val eventId: String,val index: Int,val previous: Segment)

class MainActivity : ComponentActivity() {
    private val store by lazy { ShowStore(getSharedPreferences("wheel", MODE_PRIVATE)) }
    private val pins by lazy { PinStore(this) }
    private var unlocked by mutableStateOf(false)
    override fun onStop() {
        super.onStop()
        if(!isChangingConfigurations) unlocked=false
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
        setContent {
            var boot by remember { mutableStateOf<Result<BootState>?>(null) }
            LaunchedEffect(Unit) {
                boot=withContext(Dispatchers.IO) {
                    runCatching {
                        check(pins.initialize())
                        val library=store.library()
                        val recovered=store.recoverPending()
                        BootState(library,store.history(),recovered)
                    }
                }
            }
            val startup=boot
            if(startup==null || startup.isFailure) {
                MaterialTheme(colorScheme=StudioColors) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            if(startup==null) { CircularProgressIndicator();Text("Cargando estudio") }
                            else Text("No se pudo abrir el almacenamiento local protegido. No se restablecieron los datos. Revisa el dispositivo y reinicia la aplicación.")
                        }
                    }
                }
            } else {
            val initial=startup.getOrThrow()
            var library by remember { mutableStateOf(initial.library) }
            var stage by remember { mutableStateOf(false) }
            var adminPage by remember { mutableStateOf(StudioPage.HOME) }
            var history by remember { mutableStateOf(initial.history) }
            var journalStatus by remember { mutableStateOf(if(initial.recovered) "" else "No se pudo recuperar el registro. Revisa el almacenamiento antes de iniciar otra ronda.") }
            val scope=rememberCoroutineScope()
            var pendingExport by remember { mutableStateOf<List<ResultEntry>>(emptyList()) }
            var exportStatus by remember { mutableStateOf("") }
            val exporter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
                val data=pendingExport
                pendingExport=emptyList()
                if(uri!=null && data.isNotEmpty()) scope.launch {
                    val ok=withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openOutputStream(uri,"wt")?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                                writer.write("\uFEFF")
                                writer.write(Csv.row(listOf("Evento","Resultado","Fecha UTC de inicio","ID evento","ID ronda","Estado"))+"\r\n")
                                data.forEach { writer.write(Csv.row(listOf(it.event,it.label,Instant.ofEpochMilli(it.time).toString(),it.eventId,it.roundId,it.status.name))+"\r\n") }
                            } ?: error("No se pudo abrir el archivo")
                        }.isSuccess
                    }
                    exportStatus=if(ok) "Historial exportado" else "No se pudo exportar"
                } else exportStatus="Exportación cancelada"
            }
            var imageTarget by remember { mutableStateOf<ImageTarget?>(null) }
            var imageBusy by remember { mutableStateOf(false) }
            var imageStatus by remember { mutableStateOf("") }
            val assets=remember { ImageAssets(this) }
            val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                val target=imageTarget
                imageTarget=null
                if(uri==null || target==null) { imageBusy=false;imageStatus="Importación cancelada" }
                else scope.launch {
                    val imported=withContext(Dispatchers.IO) { runCatching { assets.importImage(uri) } }
                    val event=library.events.firstOrNull { it.id==target.eventId }
                    val id=imported.getOrNull()
                    if(id!=null && event!=null && event.wheel.segments.getOrNull(target.index)==target.previous) {
                        val changed=event.copy(wheel=event.wheel.copy(segments=event.wheel.segments.mapIndexed { i,slot -> if(i==target.index) slot.copy(imageId=id) else slot }))
                        val next=library.copy(events=library.events.map { if(it.id==event.id) changed else it })
                        store.saveLibrary(next);library=next;imageStatus="Imagen guardada"
                    } else imageStatus=if(id==null) "No se pudo importar la imagen. Comprueba el formato, tamaño y espacio libre." else "La casilla cambió; no se aplicó la imagen"
                    imageBusy=false
                }
            }
            val settings=library.active
            val theme=settings.theme
            fun update(value: EventLibrary) { store.saveLibrary(value);library=value }
            MaterialTheme(colorScheme=if(stage) darkColorScheme(primary=Color(theme.accent),background=Color(theme.dark),surface=Color(theme.light),onPrimary=Color(0xFF30200C)) else StudioColors) {
                BackHandler(stage) { }
                LaunchedEffect(stage) { immersive(stage) }
                if(stage) LiveStage(settings,{ lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) },{ entry ->
                    withContext(Dispatchers.IO) { store.beginRound(entry) }
                },{ id ->
                    val ok=withContext(Dispatchers.IO) { store.finishRound(id) }
                    history=withContext(Dispatchers.IO) { store.history() }
                    if(!ok) journalStatus="El cierre del registro no pudo confirmarse."
                    ok
                },{
                    unlocked=false;stage=false
                    journalStatus="Comprobando el registro local…"
                    scope.launch {
                        val checked=withContext(Dispatchers.IO) { store.recoverPending() to store.history() }
                        history=checked.second
                        journalStatus=if(checked.first) "" else "No se pudo recuperar el registro pendiente. Reinicia la app después de revisar el almacenamiento."
                    }
                })
                else if(imageBusy) Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                        CircularProgressIndicator();Spacer(Modifier.height(16.dp));Text("Procesando almacenamiento")
                    }
                }
                else if(!unlocked) PinScreen(pins) { unlocked=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
                else AdminScreen(library,history,pins,::update,{stage=true},{unlocked=false},{ data ->
                    pendingExport=data.toList();exportStatus="";exporter.launch("ruletea-historial.csv")
                },exportStatus,{ index ->
                    val slot=settings.wheel.segments.getOrNull(index)
                    if(slot!=null && !imageBusy) {
                        imageTarget=ImageTarget(settings.id,index,slot);imageBusy=true;imageStatus="";unlocked=false
                        try { imagePicker.launch("image/*") } catch(_: Exception) { imageTarget=null;imageBusy=false;imageStatus="No hay selector de imágenes disponible" }
                    }
                },imageStatus,{
                    if(!imageBusy) {
                        val savedLibrary=library
                        val referenced=savedLibrary.referencedImages()
                        imageBusy=true;imageStatus=""
                        scope.launch {
                            val result=withContext(Dispatchers.IO) { runCatching {
                                check(store.confirmLibrary(savedLibrary)) { "No se pudieron guardar las referencias" }
                                assets.cleanup(referenced)
                            } }
                            imageStatus=result.fold({ "Imágenes eliminadas: "+it.deleted+" · "+it.bytes/1024+" KB liberados"+(if(it.failed>0) " · "+it.failed+" sin eliminar" else "") },{ "No se pudo liberar espacio" })
                            imageBusy=false
                        }
                    }
                },journalStatus,adminPage,{adminPage=it})
            }
            }
        }
    }
}
