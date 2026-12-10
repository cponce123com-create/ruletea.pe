package pe.ruletea.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import pe.ruletea.engine.*

class RemoteControlUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun controlsRespectRoundPauseAndPendingState() {
        var state by mutableStateOf(HostControlState(ready=true))
        var pending by mutableStateOf(false)
        val actions=mutableListOf<RemoteAction>()
        compose.setContent { StudioTheme { RemoteCommandPanel(state,pending){actions.add(it)} } }
        compose.onNodeWithText("Girar ruleta").assertExists()
        compose.onNodeWithTag("remote-start").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(RemoteAction.START),actions);state=state.copy(running=true) }
        compose.onNodeWithTag("remote-start").assertIsNotEnabled()
        compose.onNodeWithTag("remote-pause").performClick()
        compose.runOnIdle { assertEquals(RemoteAction.PAUSE_STARTS,actions.last());state=state.copy(running=false,paused=true) }
        compose.onNodeWithTag("remote-start").assertIsNotEnabled()
        compose.onNodeWithTag("remote-pause").performClick()
        compose.runOnIdle { assertEquals(RemoteAction.RESUME_STARTS,actions.last());state=state.copy(paused=false,muted=true) }
        compose.onNodeWithTag("remote-mute").performClick()
        compose.runOnIdle { assertEquals(RemoteAction.UNMUTE,actions.last());pending=true }
        compose.onNodeWithTag("remote-start").assertIsNotEnabled()
        compose.onNodeWithTag("remote-pause").assertIsNotEnabled()
        compose.onNodeWithTag("remote-mute").assertIsNotEnabled()
    }
    @Test fun hostRequiresExplicitApprovalAndDoesNotDisplayInvitationAfterProof() {
        var approved=false
        var rejected=false
        compose.setContent { StudioTheme {
            RemoteHostDialog(RemoteLinkState.APPROVAL,"private","",HostControlState(),{},{approved=true},{rejected=true},{})
        } }
        compose.onNodeWithTag("remote-invitation").assertDoesNotExist()
        compose.runOnIdle { assertFalse(approved);assertFalse(rejected) }
        compose.onNodeWithTag("remote-approve").performClick()
        compose.runOnIdle { assertTrue(approved);assertFalse(rejected) }
    }
}
