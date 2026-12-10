package pe.ruletea.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class EventWizardUiTest {
    @get:Rule val compose=createComposeRule()

    @Test fun wizardRequiresNameAndCreatesSelectedTemplateOnlyAtConfirmation() {
        val event=AtomicReference<ShowSettings?>()
        compose.setContent {
            StudioTheme {
                var open by remember { mutableStateOf(true) }
                Box(Modifier.fillMaxSize()) {
                    Text("Estudio")
                    if(open) EventWizard({open=false}) { event.set(it);open=false }
                }
            }
        }
        compose.onNodeWithTag("template-CHRISTMAS").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("wizard-next").performClick()
        compose.onNodeWithTag("wizard-next").assertIsNotEnabled()
        compose.onNodeWithTag("wizard-title").performScrollTo().performTextInput("Chocolatada QA")
        compose.onNodeWithTag("wizard-title").performImeAction()
        compose.onNodeWithTag("wizard-plus").performScrollTo().performClick()
        compose.onNodeWithTag("wizard-next").assertIsEnabled().performClick()
        compose.onNodeWithText("Revisa tu evento").assertExists()
        compose.runOnIdle { assertNull(event.get()) }
        compose.onNodeWithTag("wizard-next").performClick()
        compose.runOnIdle {
            val value=checkNotNull(event.get())
            assertEquals("Chocolatada QA",value.wheel.title)
            assertEquals(25,value.wheel.segments.size)
            assertEquals(45,value.wheel.durationSeconds)
            assertEquals(StageTheme.CHRISTMAS,value.theme)
        }
    }

    @Test fun cancelDoesNotCreateEvent() {
        val event=AtomicReference<ShowSettings?>()
        compose.setContent {
            StudioTheme {
                var open by remember { mutableStateOf(true) }
                if(open) EventWizard({open=false}) { event.set(it);open=false }
                else Text("Estudio")
            }
        }
        compose.onNodeWithText("Cancelar",substring=false).performClick()
        compose.onNodeWithText("Estudio",substring=false).assertExists()
        compose.runOnIdle { assertNull(event.get()) }
    }
}
