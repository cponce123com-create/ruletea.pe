package pe.ruletea.app

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import pe.ruletea.engine.Segment
import pe.ruletea.engine.WheelConfig
import java.util.concurrent.atomic.AtomicBoolean

class StudioNavigationTest {
    @get:Rule val compose=createComposeRule()

    @Test fun scenarioActionRemainsAvailableAcrossSections() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val event=ShowSettings(WheelConfig("Evento de prueba",listOf(Segment("Alfa",0xFF346F55),Segment("Beta",0xFFB85050)),45),id="test")
        val launched=AtomicBoolean(false)
        compose.setContent {
            var page by remember { mutableStateOf(StudioPage.HOME) }
            var library by remember { mutableStateOf(EventLibrary(listOf(event),event.id)) }
            MaterialTheme(colorScheme=StudioColors) {
                AdminScreen(library,emptyList(),PinStore(context.getSharedPreferences("ui-test",Context.MODE_PRIVATE)),
                    {library=it},{launched.set(true)},{},{}, "",{}, "",{}, "",page,{page=it})
            }
        }
        compose.onNodeWithTag("studio-launch").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Ruleta",ignoreCase=false).performClick()
        compose.onNodeWithText("Editor de ruleta",substring=false).assertExists()
        compose.onNodeWithTag("studio-launch").assertIsDisplayed()
        compose.onNodeWithText("Ajustes",ignoreCase=false).performClick()
        compose.onNodeWithText("Producción",substring=false).assertExists()
        compose.onNodeWithText("Historial",ignoreCase=false).performClick()
        compose.onNodeWithText("Resultados registrados",substring=false).assertExists()
        compose.onNodeWithTag("studio-launch").performClick()
        compose.runOnIdle { assertTrue(launched.get()) }
    }
}
