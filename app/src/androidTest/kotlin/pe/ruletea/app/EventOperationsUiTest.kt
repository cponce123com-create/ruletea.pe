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
    @Test fun pastedNamesRequireReviewAndDuplicateAcknowledgement() {
        val settings=ShowStore.newEvent()
        val original=EventOperations(settings.id,participants=listOf(FreeParticipant("existing","Ana")))
        var result by mutableStateOf<EventCommand.RegisterBatch?>(null)
        compose.setContent { StudioTheme {
            ParticipantBatchDialog(original,{}, {result=it})
        } }
        compose.onNodeWithTag("batch-names").performTextInput("Ana\nLuis\nLUIS")
        compose.onNodeWithTag("batch-names").performImeAction()
        compose.onNodeWithTag("batch-confirm").performClick()
        compose.onNodeWithTag("batch-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("batch-allow-duplicates").performScrollTo().performClick()
        compose.onNodeWithTag("batch-confirm").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(listOf("Ana","Luis","LUIS"),result?.participants?.map { it.alias })
            assertEquals(3,result?.participants?.map { it.id }?.distinct()?.size)
        }
    }
    @Test fun guidedModeCannotAdvanceUntilSavedAndReviewBlocksInsufficientRoster() {
        val settings=ShowStore.newEvent()
        var ops by mutableStateOf(EventOperations(settings.id))
        val next=AtomicReference<SetupStep?>()
        compose.setContent { StudioTheme {
            EventOperationsScreen(settings,ops,emptyList(),false,"",{ command ->
                val applied=ops.apply(command)
                if(applied is OperationResult.Saved) ops=applied.value
            },{},{},{},initialTab=OpsTab.MODE,guideStep=SetupStep.MODE,guideNext={next.set(SetupStep.PRIZES)})
        } }
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("guide-mode-MIXED"))
        compose.onNodeWithTag("guide-mode-MIXED").performClick()
        compose.onNodeWithTag("setup-next").assertIsNotEnabled()
        compose.onNodeWithTag("ops-list").performScrollToNode(hasTestTag("guide-mode-save"))
        compose.onNodeWithTag("guide-mode-save").performClick()
        compose.onNodeWithTag("setup-next").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(DrawMode.MIXED,ops.drawRules.mode);assertEquals(SetupStep.PRIZES,next.get()) }
    }
    @Test fun reviewRequiresEligibleParticipantsAndEnablesOnlyWhenReady() {
        val settings=ShowStore.newEvent()
        var ops by mutableStateOf(EventOperations(settings.id,drawRules=DrawRules(DrawMode.NUMBERS,settings.wheel.segments.first().label)))
        var opened by mutableStateOf(false)
        compose.setContent { StudioTheme {
            SetupReview(settings,ops,"",false,{},{},{},{opened=true})
        } }
        compose.onNodeWithTag("setup-launch").assertIsNotEnabled()
        compose.runOnIdle { ops=ops.copy(participants=listOf(FreeParticipant("p","Ana"),FreeParticipant("q","Luis"))) }
        compose.onNodeWithTag("setup-launch").assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(opened) }
    }
    @Test fun batchDialogWaitsForDurableAcknowledgementAndRetainsListOnFailure() {
        val settings=ShowStore.newEvent()
        var ops by mutableStateOf(EventOperations(settings.id))
        var busy by mutableStateOf(false)
        var status by mutableStateOf("")
        var revision by mutableStateOf(0L)
        var open by mutableStateOf(true)
        var attempt: EventCommand.RegisterBatch?=null
        compose.setContent { StudioTheme {
            if(open) ParticipantBatchDialog(ops,{open=false},{attempt=it;busy=true},busy,status,revision)
        } }
        compose.onNodeWithTag("batch-names").performTextInput("Ana\nLuis")
        compose.onNodeWithTag("batch-names").performImeAction()
        compose.onNodeWithTag("batch-confirm").performClick()
        compose.onNodeWithTag("batch-confirm").performClick()
        compose.onNodeWithTag("batch-saving").assertExists()
        compose.onNodeWithTag("batch-confirm").assertIsNotEnabled()
        compose.runOnIdle { status="No se confirmó el registro";busy=false;revision++ }
        compose.onNodeWithTag("batch-failure").assertExists()
        compose.onNodeWithText("1. Ana").assertExists()
        compose.onNodeWithTag("batch-confirm").assertIsEnabled().performClick()
        compose.runOnIdle {
            val batch=checkNotNull(attempt)
            assertEquals(listOf("Ana","Luis"),batch.participants.map { it.alias })
            ops=assertIsSaved(ops.apply(batch));status="Cambios guardados";busy=false;revision++
        }
        compose.onNodeWithTag("batch-confirm").assertDoesNotExist()
        compose.runOnIdle { assertFalse(open);assertEquals(2,ops.participants.size) }
    }
    private fun assertIsSaved(result: OperationResult)= (result as OperationResult.Saved).value
    @Test fun individualDuplicateRequiresConsentAndEditingResetsIt() {
        val people=listOf(FreeParticipant("p","Ana María",true),FreeParticipant("q","Luis"))
        val result=AtomicReference<String?>()
        compose.setContent { StudioTheme { AliasDialog({},people=people) {result.set(it)} } }
        compose.onNodeWithTag("ops-alias").performTextReplacement("ANA MARÍA")
        compose.onNodeWithTag("ops-duplicate-warning").assertExists()
        compose.onNodeWithTag("ops-confirm-person").assertIsNotEnabled()
        compose.onNodeWithTag("ops-duplicate-confirm").performScrollTo().performClick()
        compose.onNodeWithTag("ops-confirm-person").assertIsEnabled()
        compose.onNodeWithTag("ops-alias").performTextReplacement("Luis")
        compose.onNodeWithTag("ops-confirm-person").assertIsNotEnabled()
        compose.onNodeWithTag("ops-duplicate-confirm").performScrollTo().performClick()
        compose.onNodeWithTag("ops-confirm-person").performClick()
        compose.runOnIdle { assertEquals("Luis",result.get()) }
    }
    @Test fun winnerEditorRequiresConsentForHomonymsIncludingRetiredPeople() {
        val people=listOf(FreeParticipant("p","Ana",true),FreeParticipant("q","Luis"))
        val result=AtomicReference<FreeParticipant?>()
        compose.setContent { StudioTheme { WinnerEditor("Registrar ganador","Premio",people,{}) {result.set(it)} } }
        compose.onNodeWithTag("ops-winner-alias").performScrollTo().performTextReplacement("ANA")
        compose.onNodeWithTag("ops-duplicate-warning").assertExists()
        compose.onNodeWithText("01 · Ana (retirado)").assertExists()
        compose.onNodeWithTag("ops-confirm-winner").assertIsNotEnabled()
        compose.onNodeWithTag("ops-duplicate-confirm").performScrollTo().performClick()
        compose.onNodeWithTag("ops-confirm-winner").performClick()
        compose.runOnIdle {
            assertEquals("ANA",result.get()?.alias)
            assertNotEquals("p",result.get()?.id)
        }
    }
    @Test fun closingWithUnresolvedResultsRequiresExplicitAcknowledgement() {
        val row=RoundRecord("Evento","Canasta",1,"e","r")
        val value=EventOperations("e",gifts=listOf(EventGift("g","Canasta",1)),winners=listOf(WinnerRound(row)))
        var confirmed=false
        compose.setContent { StudioTheme { CloseEventDialog(EventOverview(value,emptyList()),{}) {confirmed=true} } }
        compose.onNodeWithTag("ops-delivery-summary").assertExists()
        compose.onNodeWithTag("ops-confirm-close").assertIsNotEnabled()
        compose.onNodeWithTag("ops-close-accept").performScrollTo().performClick()
        compose.onNodeWithTag("ops-confirm-close").assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(confirmed) }
    }
}
