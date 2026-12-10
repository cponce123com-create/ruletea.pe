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

class MainActivity : ComponentActivity() {
    private val store by lazy { ShowStore(getSharedPreferences("wheel", MODE_PRIVATE)) }
    private val pins by lazy { PinStore(getSharedPreferences("admin_access", MODE_PRIVATE)) }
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
        setContent {
            var library by remember { mutableStateOf(store.library()) }
            var stage by remember { mutableStateOf(false) }
            var history by remember { mutableStateOf(store.history()) }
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
                                writer.write(Csv.row(listOf("Evento","Resultado","Fecha UTC","ID evento"))+"\r\n")
                                data.forEach { writer.write(Csv.row(listOf(it.event,it.label,Instant.ofEpochMilli(it.time).toString(),it.eventId))+"\r\n") }
                            } ?: error("No se pudo abrir el archivo")
                        }.isSuccess
                    }
                    exportStatus=if(ok) "Historial exportado" else "No se pudo exportar"
                } else exportStatus="Exportación cancelada"
            }
            val settings=library.active
            val theme=settings.theme
            fun update(value: EventLibrary) { store.saveLibrary(value);library=value }
            MaterialTheme(colorScheme=darkColorScheme(primary=Color(theme.accent),background=Color(theme.dark),surface=Color(theme.light))) {
                BackHandler(stage) { }
                LaunchedEffect(stage) { immersive(stage) }
                if(stage) LiveStage(settings,{ lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) },{entry -> store.append(entry.copy(eventId=settings.id)); history=store.history() },{
                    unlocked=false;stage=false
                })
                else if(!unlocked) PinScreen(pins) { unlocked=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
                else AdminScreen(library,history,pins,::update,{stage=true},{unlocked=false},{ data ->
                    pendingExport=data.toList();exportStatus="";exporter.launch("ruletea-historial.csv")
                },exportStatus)
            }
        }
    }
}
