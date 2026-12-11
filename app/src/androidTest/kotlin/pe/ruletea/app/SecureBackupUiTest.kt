package pe.ruletea.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SecureBackupUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun exportRequiresMatchingLongPassword() {
        var supplied: CharArray?=null
        compose.setContent { StudioTheme { SecureBackupDialog(false,{}, { supplied=it }) } }
        compose.onNodeWithTag("backup-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("backup-password").performTextReplacement("frase larga de prueba")
        compose.onNodeWithTag("backup-repeat").performTextReplacement("otra frase larga")
        compose.onNodeWithTag("backup-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("backup-repeat").performTextReplacement("frase larga de prueba")
        compose.onNodeWithTag("backup-confirm").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertArrayEquals("frase larga de prueba".toCharArray(),supplied)
            supplied?.fill(0.toChar())
        }
    }
    @Test fun reviewShowsSpecificLossBeforeConfirmation() {
        val row=pe.ruletea.engine.RoundRecord("Evento anterior","Canasta antigua",1,"e","old")
        val review=RestoreHistoryReview("new","digest",pe.ruletea.engine.RestoreHistoryMerge(emptyList(),listOf(row)))
        var accepted=false
        compose.setContent { StudioTheme { RestoreHistoryDialog(review,{}, { accepted=true }) } }
        compose.onNodeWithText("1. Evento anterior · Canasta antigua").assertExists()
        compose.runOnIdle { assertFalse(accepted) }
        compose.onNodeWithTag("restore-loss-confirm").performClick()
        compose.runOnIdle { assertTrue(accepted) }
    }
    @Test fun archiveRequiresExactEventNameAndExplicitTransferConsent() {
        var supplied: CharArray?=null
        compose.setContent { StudioTheme { SecureBackupDialog(false,{}, { supplied=it },archiveTitle="Evento cerrado") } }
        compose.onNodeWithTag("backup-password").performScrollTo().performTextReplacement("frase larga de prueba")
        compose.onNodeWithTag("backup-repeat").performScrollTo().performTextReplacement("frase larga de prueba")
        compose.onNodeWithTag("backup-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("archive-title").performScrollTo().performTextReplacement("Evento cerrado")
        compose.onNodeWithTag("backup-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("archive-acknowledge").performScrollTo().performClick()
        compose.onNodeWithTag("backup-confirm").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertArrayEquals("frase larga de prueba".toCharArray(),supplied)
            supplied?.fill(0.toChar())
        }
    }
}
