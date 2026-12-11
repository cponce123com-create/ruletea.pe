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
import org.junit.Assert.assertEquals
import pe.ruletea.engine.EventOperations
import pe.ruletea.engine.DrawRules
import pe.ruletea.engine.DrawMode
import java.util.concurrent.atomic.AtomicReference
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
                AdminScreen(library,emptyList(),PinStore(context,"ui-test","pe.ruletea.test.ui"),
                    {library=it},{launched.set(true)},{},{}, "",{}, "",{}, "",page,{page=it})
            }
        }
        compose.onNodeWithTag("studio-launch").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("studio-nav-1").performClick()
        compose.onNodeWithTag("studio-page-heading").assertTextContains("Mis eventos")
        compose.onNodeWithTag("studio-nav-3").performClick()
        compose.onNodeWithText("Producción",substring=false).assertExists()
        compose.onNodeWithTag("studio-list").performScrollToNode(hasTestTag("more-wheel"))
        compose.onNodeWithTag("more-wheel").performClick()
        compose.onNodeWithText("Editor de ruleta",substring=false).assertExists()
        compose.onNodeWithTag("studio-launch").assertIsDisplayed()
        compose.onNodeWithTag("studio-nav-2").performClick()
        compose.onNodeWithText("Resultados registrados",substring=false).assertExists()
        compose.onNodeWithTag("studio-launch").performClick()
        compose.runOnIdle { assertTrue(launched.get()) }
    }

    @Test fun guidedModeAndWinnerLinksAndReadiness() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val event=ShowStore.newEvent("Flujo QA")
        val requested=AtomicReference<OpsTab?>()
        val ops=EventOperations(event.id,drawRules=DrawRules(DrawMode.NUMBERS,event.wheel.segments.first().label))
        compose.setContent {
            StudioTheme {
                AdminScreen(EventLibrary(listOf(event),event.id),emptyList(),PinStore(context,"ui-flow-test","pe.ruletea.test.flow"),
                    {},{},{},{}, "",{}, "",{}, "",StudioPage.HOME,{},
                    operations=ops,openManager={requested.set(it)})
            }
        }
        compose.onNodeWithTag("studio-launch").assertIsNotEnabled()
        compose.onNodeWithTag("studio-draw-block").assertExists()
        compose.onNodeWithTag("studio-list").performScrollToNode(hasTestTag("studio-quick-access"))
        compose.onNodeWithTag("studio-quick-access").performClick()
        compose.onNodeWithTag("studio-list").performScrollToNode(hasTestTag("flow-mode"))
        compose.onNodeWithTag("flow-mode").performClick()
        compose.runOnIdle { assertEquals(OpsTab.MODE,requested.get()) }
        compose.onNodeWithTag("studio-list").performScrollToNode(hasTestTag("flow-winners"))
        compose.onNodeWithTag("flow-winners").performClick()
        compose.runOnIdle { assertEquals(OpsTab.WINNERS,requested.get()) }
    }
}
