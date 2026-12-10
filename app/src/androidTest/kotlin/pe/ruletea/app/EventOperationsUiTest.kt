package pe.ruletea.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import pe.ruletea.engine.*
import java.util.concurrent.atomic.AtomicReference

class EventOperationsUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun closedEventDisablesNewRegistrationsButAllowsReport() {
        val settings=ShowStore.newEvent()
        val command=AtomicReference<EventCommand?>()
        compose.setContent { StudioTheme {
            EventOperationsScreen(settings,EventOperations(settings.id,closedAt=1),emptyList(),false,"",
                {command.set(it)},{},{},{})
        } }
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("ops-add-gift"))
        compose.onNodeWithTag("ops-add-gift").assertIsNotEnabled()
        compose.onNodeWithTag("ops-PEOPLE").performClick()
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("ops-add-person"))
        compose.onNodeWithTag("ops-add-person").assertIsNotEnabled()
        compose.onNodeWithTag("ops-BRAND").performClick()
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("ops-report"))
        compose.onNodeWithTag("ops-report").assertIsEnabled()
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("ops-close"))
        compose.onNodeWithTag("ops-close").assertIsNotEnabled()
        compose.runOnIdle { assertNull(command.get()) }
    }
}
