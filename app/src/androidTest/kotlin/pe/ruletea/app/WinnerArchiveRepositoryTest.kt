package pe.ruletea.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.*
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WinnerArchiveRepositoryTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="winner-"+UUID.randomUUID()
    private val alias="pe.ruletea.test."+name
    private fun repo()=StudioRepository(context,name,name+"-pin",alias)
    @After fun clean() {
        context.deleteSharedPreferences(name)
        context.deleteSharedPreferences(name+"-pin")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null);deleteEntry(alias);deleteEntry(alias+".ops") }
    }
    @Test fun capturesAndRecoversWithPrivateAssignment()=runBlocking {
        val first=repo()
        val event=first.initialize().getOrThrow().library.active
        val label=event.wheel.segments.first().label
        fun record(id:String)=RoundRecord(event.wheel.title,label,100,event.id,id)
        val person=FreeParticipant("p","Nombre privado")
        assertTrue(first.beginFor(record("a"),person))
        assertEquals(RoundStatus.PENDING,first.operations(event.id).getOrThrow().winners.single().round.status)
        assertTrue(first.finish("a").ok)
        assertTrue(first.finish("a").ok)
        assertTrue(first.begin(record("b")))
        assertTrue(first.finish("b").ok)
        assertTrue(first.eventCommand(event.id,EventCommand.AssignWinner("b",person)).getOrThrow() is OperationResult.Saved)
        assertTrue(first.beginFor(record("c"),person))
        first.releaseSession()
        val reopened=repo().initialize().getOrThrow()
        assertEquals(3,reopened.operations.winners.size)
        assertEquals("p",reopened.operations.winners.first { it.round.roundId=="a" }.participantId)
        assertEquals("p",reopened.operations.winners.first { it.round.roundId=="b" }.participantId)
        assertEquals(RoundStatus.RECOVERED,reopened.operations.winners.first { it.round.roundId=="c" }.round.status)
        assertNull(reopened.operations.confirmedRound("c",reopened.history))
        assertFalse(reopened.operations.report(event.wheel.title).flatten().contains("Nombre privado"))
        assertFalse(context.getSharedPreferences(name,Context.MODE_PRIVATE).all.toString().contains("Nombre privado"))
    }
}
