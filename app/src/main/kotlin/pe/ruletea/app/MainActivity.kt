package pe.ruletea.app

import android.os.Bundle
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    private val store by lazy { ShowStore(getSharedPreferences("wheel", MODE_PRIVATE)) }
    private fun immersive(active: Boolean) {
        requestedOrientation = if(active) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val controller = WindowCompat.getInsetsController(window,window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
            var settings by remember { mutableStateOf(store.load()) }
            var stage by remember { mutableStateOf(false) }
            var history by remember { mutableStateOf(store.history()) }
            val theme=settings.theme
            MaterialTheme(colorScheme=darkColorScheme(primary=Color(theme.accent),background=Color(theme.dark),surface=Color(theme.light))) {
                BackHandler(stage) { /* Stage handles back between rounds. */ }
                LaunchedEffect(stage) { immersive(stage) }
                if(stage) LiveStage(settings,{ entry -> store.append(entry); history=store.history() },{ stage=false })
                else AdminScreen(settings,history,{ settings=it; store.save(it) },{ stage=true })
            }
        }
    }
}
