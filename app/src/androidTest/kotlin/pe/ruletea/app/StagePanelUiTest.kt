package pe.ruletea.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import pe.ruletea.engine.Segment
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import pe.ruletea.engine.ShowPhase

class StagePanelUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun startWaitsForTextureAndConfirmedResultIsNotShownWhileRunning() {
        var ready by mutableStateOf(false)
        var running by mutableStateOf(false)
        var result by mutableStateOf<String?>(null)
        val settings=ShowStore.newEvent("QA escenario")
        compose.setContent { StudioTheme {
            StagePanel(settings,if(running) "GIRO" else "ESCENARIO LISTO",
                if(running) ShowPhase.CRUISE else ShowPhase.COMPLETE,running,0,result,null,true,{1f},null,ready,false,false,
                {running=true},{},Modifier.fillMaxSize())
        } }
        compose.onNodeWithTag("stage-start").assertIsNotEnabled()
        compose.onNodeWithText("Girar ruleta").assertExists()
        compose.onNodeWithText("Iniciar demostración").assertDoesNotExist()
        compose.onNodeWithText("DEMOSTRACIÓN GRATUITA").assertDoesNotExist()
        compose.runOnIdle { ready=true }
        compose.onNodeWithTag("stage-start").assertIsEnabled().performClick()
        compose.onNodeWithTag("stage-confirmed").assertDoesNotExist()
        compose.onNodeWithTag("stage-start").assertDoesNotExist()
        compose.runOnIdle { result="Resultado de prueba";running=false }
        compose.onNodeWithTag("stage-confirmed").performScrollTo().assertExists()
        compose.onNodeWithText("Resultado de prueba").assertExists()
    }
    @Test fun optionalControlsAreDiscreetAndRemainReachable() {
        val settings=ShowStore.newEvent()
        var remoteOpened by mutableStateOf(false)
        compose.setContent { StudioTheme {
            StagePanel(settings,"ESCENARIO LISTO",ShowPhase.COMPLETE,false,0,null,null,true,{1f},null,true,false,false,{},{},
                Modifier.fillMaxSize(),openRemote={remoteOpened=true},choosePerson={})
        } }
        compose.onNodeWithTag("stage-start").assertIsEnabled()
        compose.onNodeWithTag("stage-remote").assertDoesNotExist()
        compose.onNodeWithTag("stage-admin-tools").performScrollTo().performClick()
        compose.onNodeWithTag("stage-remote").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(remoteOpened) }
        compose.onNodeWithTag("stage-choose-person").performScrollTo().assertIsEnabled()
    }
    @Test fun startRemainsVisibleWhenScrollingControlsAtLargeFontScale() {
        val settings=ShowStore.newEvent("Evento de accesibilidad")
        var starts=0
        var remoteOpened=false
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,2f)) {
                StudioTheme {
                    Box(Modifier.width(300.dp).height(270.dp)) {
                        StagePanel(settings,"ESCENARIO LISTO",ShowPhase.COMPLETE,false,0,null,null,true,{1f},null,true,false,false,
                            {starts++},{},Modifier.fillMaxSize(),openRemote={remoteOpened=true},choosePerson={})
                    }
                }
            }
        }
        compose.onNodeWithTag("stage-start").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("stage-admin-tools").performScrollTo().performClick()
        compose.onNodeWithTag("stage-remote").performScrollTo().performClick()
        compose.onNodeWithTag("stage-start").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(remoteOpened);assertEquals(1,starts) }
    }

    @Test fun denseLegendAndFullResultAreAccessibleWithoutChangingLabels() {
        val base=ShowStore.newEvent("Premios")
        val settings=base.copy(wheel=base.wheel.copy(segments=List(60) { Segment("Obsequio "+(it+1),0xFF234567) }))
        compose.setContent { StudioTheme {
            Column(Modifier.fillMaxSize()) {
                WheelLegendButton(settings.wheel)
                ResultPresentation(settings,"Obsequio 60",null,false,{1f},resultReference="Casilla 60",prizeNote="Premio especial")
            }
        } }
        compose.onNodeWithTag("stage-result-reference").assertTextEquals("Casilla 60")
        compose.onNodeWithTag("stage-result-text").assertTextEquals("Obsequio 60")
        compose.onNodeWithText("Premio: Premio especial").assertExists()
        compose.onNodeWithTag("wheel-legend-open").performClick()
        compose.onNodeWithTag("wheel-legend-list").performScrollToIndex(59)
        compose.onNodeWithTag("wheel-legend-59").assertTextEquals("Casilla 60 — Obsequio 60")
    }
}
