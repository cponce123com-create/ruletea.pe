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
    @Test fun participantEditRetirementAndDefaultExclusionAreWired() {
        val settings=ShowStore.newEvent()
        val value=EventOperations(settings.id,participants=listOf(FreeParticipant("p","Ana"),FreeParticipant("q","Luis")),
            drawRules=DrawRules(DrawMode.NUMBERS,settings.wheel.segments.first().label))
        val command=AtomicReference<EventCommand?>()
        compose.setContent { StudioTheme {
            EventOperationsScreen(settings,value,emptyList(),false,"",{command.set(it)},{},{},{},initialTab=OpsTab.PEOPLE)
        } }
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("ops-edit-person-p"))
        compose.onNodeWithTag("ops-edit-person-p").performClick()
        compose.onNodeWithTag("ops-alias").performTextReplacement("Ana María")
        compose.onNodeWithTag("ops-confirm-person").performClick()
        compose.runOnIdle { assertEquals(EventCommand.EditParticipant("p","Ana María"),command.get()) }
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("ops-retire-person-p"))
        compose.onNodeWithTag("ops-retire-person-p").performClick()
        compose.onNodeWithTag("ops-confirm-retirement").performClick()
        compose.runOnIdle { assertEquals(EventCommand.SetParticipantRetired("p",true),command.get()) }
        compose.onNodeWithTag("ops-MODE").performClick()
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("ops-change-mode"))
        compose.onNodeWithTag("ops-change-mode").performClick()
        compose.onNodeWithTag("ops-exclude-winners").assertIsOn().performClick()
        compose.onNodeWithTag("ops-confirm-mode").performClick()
        compose.runOnIdle { assertEquals(EventCommand.SetDrawRules(value.drawRules.copy(excludeWinners=false)),command.get()) }
    }
}
