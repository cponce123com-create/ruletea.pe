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
class EventOperationsRepositoryTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="event-repo-"+UUID.randomUUID()
    private val alias="pe.ruletea.test."+name
    private fun repo()=StudioRepository(context,name,name+"-pin",alias)
    @After fun clean() {
        context.deleteSharedPreferences(name)
        context.deleteSharedPreferences(name+"-pin")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null);deleteEntry(alias);deleteEntry(alias+".ops") }
    }
    @Test fun deliveryAndCloseUseActualJournalAndProtectEventFromDeletion() = runBlocking {
        val repository=repo()
        val initial=repository.initialize().getOrThrow().library
        val event=initial.active
        val id=event.id
        val label=event.wheel.segments.first().label
        val other=ShowStore.newEvent("Otro")
        val both=EventLibrary(initial.events+other,id)
        assertTrue(repository.save(both))
        assertTrue(repository.eventCommand(id,EventCommand.AddGift(EventGift("g",label,1))).getOrThrow() is OperationResult.Saved)
        assertTrue(repository.eventCommand(id,EventCommand.Register(FreeParticipant("p","Alias"))).getOrThrow() is OperationResult.Saved)
        val delivery=EventCommand.Deliver("real","g","p",200)
        assertEquals(OperationResult.Rejected(OperationError.ROUND),repository.eventCommand(id,delivery).getOrThrow())
        assertFalse(repository.begin(RoundRecord("Evento",label,100,other.id,"wrong")))
        assertTrue(repository.begin(RoundRecord(event.wheel.title,label,100,id,"real")))
        val pending=repository.operations(id).getOrThrow()
        assertEquals(1,pending.stock(pending.gifts.single()).reserved)
        assertEquals(0,pending.stock(pending.gifts.single()).availableForDraw)
        assertTrue(repository.finish("real").ok)
        val confirmed=repository.operations(id).getOrThrow()
        assertEquals(1,confirmed.stock(confirmed.gifts.single()).awarded)
        assertFalse(repository.begin(RoundRecord(event.wheel.title,label,101,id,"oversold")))
        assertTrue(repository.eventCommand(id,delivery).getOrThrow() is OperationResult.Saved)
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),repository.eventCommand(id,delivery).getOrThrow())
        assertTrue(repository.eventCommand(id,EventCommand.Close(300)).getOrThrow() is OperationResult.Saved)
        assertFalse(repository.begin(RoundRecord(event.wheel.title,label,400,id,"later")))
        assertFalse(repository.save(EventLibrary(listOf(other),other.id)))
        val edited=event.copy(wheel=event.wheel.copy(title="No modificar"))
        assertFalse(repository.save(EventLibrary(listOf(edited,other),id)))
        assertFalse(repository.writeDraft(event,EditorDraft(event,edited.wheel.title,edited)))
        assertTrue(repository.save(both.copy(activeId=other.id)))
        assertTrue(repository.save(both))
        repository.releaseSession()
        val reopened=repo().initialize().getOrThrow()
        assertTrue(reopened.operations.closed)
        assertEquals(1,reopened.operations.deliveries.size)
        assertEquals(0,reopened.operations.available(reopened.operations.gifts.first()))
        assertEquals(both,reopened.library)
    }
    @Test fun recoveredReservationIsReleasedWithoutRedrawAndLegacyAwardsSurviveStartup() = runBlocking {
        val repository=repo()
        val first=repository.initialize().getOrThrow()
        val event=first.library.active
        val label=event.wheel.segments.first().label
        val id=event.id
        assertTrue(repository.eventCommand(id,EventCommand.AddGift(EventGift("g",label,2))).getOrThrow() is OperationResult.Saved)
        val show=ShowStore(context.getSharedPreferences(name,Context.MODE_PRIVATE))
        val old=RoundRecord(event.wheel.title,label,1,id,"legacy-award")
        assertTrue(show.beginRound(old));assertTrue(show.finishRound(old.roundId))
        repository.releaseSession()
        val migrating=repo()
        val migrated=migrating.initialize().getOrThrow().operations
        assertEquals(listOf(old),migrated.legacyAwards)
        assertEquals(1,migrated.stock(migrated.gifts.single()).availableForDraw)
        migrating.releaseSession()
        val active=repo()
        active.initialize().getOrThrow()
        assertTrue(active.begin(RoundRecord(event.wheel.title,label,2,id,"interrupted")))
        val pending=active.operations(id).getOrThrow()
        assertEquals(1,pending.stock(pending.gifts.single()).reserved)
        active.releaseSession()
        val reopened=repo().initialize().getOrThrow().operations
        assertEquals(1,reopened.legacyAwards.size)
        assertEquals(RoundStatus.RECOVERED,reopened.winners.single().round.status)
        assertEquals(0,reopened.stock(reopened.gifts.single()).reserved)
        assertEquals(1,reopened.stock(reopened.gifts.single()).availableForDraw)
    }
}
