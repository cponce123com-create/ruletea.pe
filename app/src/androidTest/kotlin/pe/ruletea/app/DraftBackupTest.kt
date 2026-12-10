package pe.ruletea.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DraftBackupTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="draft-backup-"+UUID.randomUUID()
    private val prefs get()=context.getSharedPreferences(name,Context.MODE_PRIVATE)
    private fun store()=ShowStore(prefs)
    @After fun clean() { context.deleteSharedPreferences(name) }

    @Test fun draftSurvivesNewAdapterAndAcceptsBlankEditableTitle() {
        val first=store()
        val library=first.library()
        val base=library.active
        val draft=EditorDraft(base,"",base.copy(volume=25))
        assertTrue(first.writeDraft(base,draft))
        assertEquals(draft,store().readDraft(library))
        assertEquals(library,store().library())
        assertTrue(first.writeDraft(base,null))
        assertNull(store().readDraft(library))
    }
    @Test fun explicitSaveClearsDraftAndStaleDraftCannotOverwrite() {
        val store=store()
        val library=store.library()
        val base=library.active
        val changed=base.copy(volume=12)
        val draft=EditorDraft(base,base.wheel.title,changed)
        assertTrue(store.writeDraft(base,draft))
        val next=EventLibrary(listOf(changed),changed.id)
        assertTrue(store.confirmEditorSave(next))
        assertNull(store.readDraft(next))
        assertFalse(store.writeDraft(base,draft))
        assertEquals(next,store.library())
    }
    @Test fun backupExcludesImageCredentialsAndHistoryAndImportsFreshIds() {
        val store=store()
        val base=store.library().active
        val image="a".repeat(64)
        val event=base.copy(wheel=base.wheel.copy(segments=base.wheel.segments.map { it.copy(imageId=image) }))
        val library=EventLibrary(listOf(event),event.id)
        val raw=store.exportConfiguration(library)
        assertFalse(raw.contains(image))
        assertFalse(raw.contains("pin_ciphertext"))
        assertFalse(raw.contains("history"))
        val result=store.importConfiguration(raw,library)
        assertEquals(library.active,result.active)
        assertEquals(2,result.events.size)
        assertNotEquals(event.id,result.events.last().id)
        assertTrue(result.events.last().wheel.segments.all { it.imageId==null })
        assertEquals(event.wheel.title,result.events.last().wheel.title)
        assertEquals(event.wheel.durationSeconds,result.events.last().wheel.durationSeconds)
    }
    @Test fun backupRejectsMalformedAndOverflowWithoutChangingSavedEvents() {
        val store=store()
        val library=store.library()
        val events=List(20) { ShowStore.newEvent("Evento "+it) }
        val full=EventLibrary(events,events.first().id)
        assertTrue(runCatching { store.importConfiguration("{}",library) }.isFailure)
        assertTrue(runCatching { store.importConfiguration(store.exportConfiguration(library),full) }.isFailure)
        assertEquals(library,store.library())
    }
}
