package pe.ruletea.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import pe.ruletea.engine.SegmentEdit
import java.util.concurrent.atomic.AtomicReference

class AdvancedEditorUiTest {
    @get:Rule val compose=createComposeRule()

    @Test fun bulkEditRequiresExplicitFieldsAndRejectsInvalidRgb() {
        val edit=AtomicReference<SegmentEdit?>()
        compose.setContent { StudioTheme {
            var open by remember { mutableStateOf(true) }
            Box(Modifier.fillMaxSize()) {
                if(open) BulkSlotDialog(3,StageTheme.GOLD,{open=false}) { edit.set(it);open=false }
            }
        } }
        compose.onNodeWithTag("bulk-apply").assertIsNotEnabled()
        compose.onNodeWithTag("bulk-recolor").performScrollTo().performClick()
        compose.onNodeWithTag("bulk-hex").performScrollTo().performTextReplacement("#AABBCCDD")
        compose.onNodeWithTag("bulk-apply").assertIsNotEnabled()
        compose.onNodeWithTag("bulk-hex").performTextReplacement("#12AB34")
        compose.onNodeWithTag("bulk-hex").performImeAction()
        compose.onNodeWithTag("bulk-apply").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(SegmentEdit(color=0xFF12AB34),edit.get()) }
    }

    @Test fun stagedReorderSupportsDirectPositionAndCommit() {
        val original=listOf(DraftSlot("Alfa",0xFF334455,key="a"),DraftSlot("Beta",0xFF445566,key="b"),DraftSlot("Gamma",0xFF556677,key="c"))
        val result=AtomicReference<List<DraftSlot>?>()
        compose.setContent { StudioTheme {
            var open by remember { mutableStateOf(true) }
            Box(Modifier.fillMaxSize()) {
                if(open) SlotOrderDialog(original,{open=false}) { result.set(it);open=false }
            }
        } }
        compose.onNodeWithTag("order-destination").performTextReplacement("3")
        compose.onNodeWithTag("order-destination").performImeAction()
        compose.onNodeWithTag("order-move").performClick()
        compose.runOnIdle { assertNull(result.get()) }
        compose.onNodeWithTag("order-apply").performClick()
        compose.runOnIdle { assertEquals(listOf("b","c","a"),result.get()?.map { it.key }) }
    }

    @Test fun cancellingReorderNeverAppliesChanges() {
        val original=listOf(DraftSlot("Alfa",0xFF334455,key="a"),DraftSlot("Beta",0xFF445566,key="b"))
        val result=AtomicReference<List<DraftSlot>?>()
        compose.setContent { StudioTheme {
            var open by remember { mutableStateOf(true) }
            Box(Modifier.fillMaxSize()) {
                if(open) SlotOrderDialog(original,{open=false}) { result.set(it);open=false }
            }
        } }
        compose.onNodeWithText("↓ Bajar").performClick()
        compose.onNodeWithText("Cancelar",substring=false).performClick()
        compose.runOnIdle { assertNull(result.get()) }
    }
}
