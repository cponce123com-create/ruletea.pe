package pe.ruletea.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.RoundStatus
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ShowStoreInstrumentedTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="test-show-"+UUID.randomUUID()
    private val prefs get()=context.getSharedPreferences(name,Context.MODE_PRIVATE)

    @Before fun reset() { prefs.edit().clear().commit() }
    @After fun cleanup() { context.deleteSharedPreferences(name) }

    @Test fun migrateLegacyConfigurationAndHistory() {
        prefs.edit().putString("config","""{"title":"Evento previo","seconds":45,"segments":[{"label":"A","color":4278190080},{"label":"B","color":4294967295}]}""")
            .putString("history","""[{"event":"Evento previo","label":"A","time":10}]""").commit()
        val store=ShowStore(prefs)
        val event=store.library().active
        assertEquals("Evento previo",event.wheel.title)
        assertEquals("legacy",event.id)
        assertEquals(CameraView.FRONT,event.cameraView)
        assertEquals(RoundStatus.REVEALED,store.history().single().status)
        assertEquals(event,ShowStore(prefs).library().active)
    }

    @Test fun roundPersistsBeforeRevealAndRecoversOnce() {
        val store=ShowStore(prefs)
        val event=store.library().active
        val item=ResultEntry(event.wheel.title,"Regalo",123L,event.id,"round-a",RoundStatus.PENDING)
        assertTrue(store.beginRound(item))
        assertTrue(store.history().isEmpty())
        assertFalse(store.beginRound(item.copy(roundId="round-b")))
        val reopened=ShowStore(prefs)
        assertTrue(reopened.recoverPending())
        val recovered=reopened.history().single()
        assertEquals(item.copy(status=RoundStatus.RECOVERED),recovered)
        assertTrue(reopened.recoverPending())
        assertEquals(1,reopened.history().size)
        assertFalse(reopened.finishRound("round-a"))
    }

    @Test fun completedResultIsIdempotent() {
        val store=ShowStore(prefs)
        val item=ResultEntry("Evento","A",456L,"event-b","round-b")
        assertTrue(store.beginRound(item))
        assertTrue(store.finishRound("round-b"))
        assertTrue(ShowStore(prefs).finishRound("round-b"))
        assertTrue(store.recoverPending())
        assertEquals(listOf(item),store.history())
    }

    @Test fun multipleEventsKeepSharedImageReferences() {
        val store=ShowStore(prefs)
        val image="a".repeat(64)
        val first=store.library().active
        val edited=first.copy(wheel=first.wheel.copy(segments=first.wheel.segments.mapIndexed { i,s -> if(i==0) s.copy(imageId=image) else s }))
        val second=edited.copy(id=UUID.randomUUID().toString())
        store.saveLibrary(EventLibrary(listOf(edited,second),second.id))
        val library=ShowStore(prefs).library()
        assertEquals(setOf(image),library.referencedImages())
        assertEquals(second.id,library.active.id)
        assertEquals(setOf(image),EventLibrary(listOf(second),second.id).referencedImages())
    }
    @Test fun corruptHistoryCannotBeOverwrittenByNewRound() {
        val broken="{invalid"
        assertTrue(prefs.edit().putString("history",broken).commit())
        val store=ShowStore(prefs)
        assertFalse(store.recoverPending())
        assertFalse(store.beginRound(ResultEntry("Event","A",10L,"event","new")))
        assertEquals(broken,prefs.getString("history",null))
    }

    @Test fun corruptEventLibraryIsNotSilentlyReplaced() {
        val broken="not-json"
        assertTrue(prefs.edit().putString("events",broken).commit())
        assertTrue(runCatching { ShowStore(prefs).library() }.isFailure)
        assertEquals(broken,prefs.getString("events",null))
    }

    @Test fun twentyEventsPersistAcrossNewAdapter() {
        val events=List(20) { ShowStore.newEvent("Evento "+it) }
        val library=EventLibrary(events,events.last().id)
        assertTrue(ShowStore(prefs).confirmLibrary(library))
        assertEquals(library,ShowStore(prefs).library())
        assertTrue(runCatching { EventLibrary(events+ShowStore.newEvent(),events.last().id) }.isFailure)
    }
}
