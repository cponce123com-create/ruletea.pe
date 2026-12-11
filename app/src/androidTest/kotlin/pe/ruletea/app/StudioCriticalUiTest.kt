package pe.ruletea.app

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.After
import pe.ruletea.engine.Segment
import pe.ruletea.engine.WheelConfig
import java.security.KeyStore
import java.util.UUID

class StudioCriticalUiTest {
    @get:Rule val compose=createComposeRule()
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="studio-ui-"+UUID.randomUUID()
    private val alias="pe.ruletea.test."+name
    private fun pins()=PinStore(context,name,alias).also { check(it.initialize()) }
    @After fun cleanup() {
        context.deleteSharedPreferences(name)
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
    }

    @Test fun editorSearchFiltersAndRetainsLaunchAction() {
        val pins=pins()
        val event=ShowSettings(WheelConfig("Evento",listOf(Segment("Alfa",0xFF346F55),Segment("Beta",0xFFB85050)),45),id="test")
        compose.setContent {
            var page by remember { mutableStateOf(StudioPage.WHEEL) }
            var library by remember { mutableStateOf(EventLibrary(listOf(event),event.id)) }
            MaterialTheme(colorScheme=StudioColors) {
                AdminScreen(library,emptyList(),pins,{library=it},{},{},{}, "",{}, "",{}, "",page,{page=it})
            }
        }
        compose.onNodeWithTag("studio-search").performScrollTo().performTextInput("Beta")
        compose.onNodeWithTag("studio-list").performScrollToIndex(2)
        compose.onNodeWithTag("slot-row-1").assertExists()
        compose.onNodeWithText("Casilla 02").assertExists()
        compose.onNodeWithText("Premio u opción").assertExists()
        // Search input also contains Beta: verify the result card, not the editable search field.
        compose.onNode(hasText("Beta",includeEditableText=false) and
            (hasTestTag("slot-row-1") or hasAnyAncestor(hasTestTag("slot-row-1"))),
            useUnmergedTree=true).assertExists()
        compose.onNodeWithTag("studio-search").assertTextContains("Beta")
        compose.onNodeWithTag("slot-row-0").assertDoesNotExist()
        compose.onNodeWithTag("studio-launch").assertExists().assertIsEnabled()
    }

    @Test fun pinCreationRequiresMatchingValidDigits() {
        val store=pins()
        compose.setContent { MaterialTheme(colorScheme=StudioColors) { PinScreen(store){} } }
        val button=compose.onNodeWithText("Crear PIN y continuar")
        button.assertIsNotEnabled()
        compose.onNodeWithTag("pin-field-PIN administrativo").performTextInput("123456")
        compose.onNodeWithTag("pin-field-Repetir PIN").performScrollTo().performTextInput("654321")
        button.assertIsNotEnabled()
        compose.onNodeWithTag("pin-field-Repetir PIN").performTextReplacement("123456")
        button.assertIsEnabled()
    }
}
