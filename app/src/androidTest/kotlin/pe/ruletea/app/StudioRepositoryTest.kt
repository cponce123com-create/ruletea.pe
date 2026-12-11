package pe.ruletea.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StudioRepositoryTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="studio-repo-"+UUID.randomUUID()
    private val alias="pe.ruletea.test."+name
    private fun repository()=StudioRepository(context,name,name+"-pin",alias)
    @After fun clean() {
        context.deleteSharedPreferences(name)
        context.deleteSharedPreferences(name+"-pin")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null);deleteEntry(alias);deleteEntry(alias+".ops") }
    }
    @Test fun durableSaveAndRoundRecoverySurviveNewAdapter() = runBlocking {
        val repo=repository()
        val boot=repo.initialize().getOrThrow()
        val event=ShowStore.newEvent("Segundo evento")
        val library=EventLibrary(boot.library.events+event,event.id)
        assertTrue(repo.save(library))
        repo.releaseSession()
        val reopened=repository()
        assertEquals(library,reopened.initialize().getOrThrow().library)
        val entry=ResultEntry(event.wheel.title,event.wheel.segments.first().label,123L,event.id,"round-repo")
        assertTrue(reopened.begin(entry))
        assertFalse(reopened.finish("invalid").ok)
        val finish=reopened.finish("round-repo")
        assertTrue(finish.ok)
        assertEquals("round-repo",finish.history.single().roundId)
    }
    @Test fun corruptedLibraryIsReportedWithoutReplacement() = runBlocking {
        val prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE)
        assertTrue(prefs.edit().putString("events","broken").commit())
        assertTrue(repository().initialize().isFailure)
        assertEquals("broken",prefs.getString("events",null))
    }
}
