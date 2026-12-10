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
}
