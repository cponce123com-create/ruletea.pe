package pe.ruletea.app

import androidx.compose.foundation.layout.fillMaxSize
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
        compose.onNodeWithTag("stage-start").performScrollTo().assertIsNotEnabled()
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
        compose.onNodeWithTag("stage-start").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("stage-remote").assertDoesNotExist()
        compose.onNodeWithTag("stage-admin-tools").performScrollTo().performClick()
        compose.onNodeWithTag("stage-remote").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(remoteOpened) }
        compose.onNodeWithTag("stage-choose-person").performScrollTo().assertIsEnabled()
    }
}
