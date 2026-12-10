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
        compose.onNodeWithTag("ops-add-gift").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("ops-PEOPLE").performClick()
        compose.onNodeWithTag("ops-add-person").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("ops-BRAND").performClick()
        compose.onNodeWithTag("ops-report").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("ops-close").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { assertNull(command.get()) }
    }
}
