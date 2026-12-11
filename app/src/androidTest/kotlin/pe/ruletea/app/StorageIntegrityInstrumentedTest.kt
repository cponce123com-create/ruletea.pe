package pe.ruletea.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.*
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StorageIntegrityInstrumentedTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="integrity-"+UUID.randomUUID()
    private val alias="pe.ruletea.test."+name
    private val prefs get()=context.getSharedPreferences(name,Context.MODE_PRIVATE)
    private fun repo(gate: StorageWriteGate?=null)=StudioRepository(context,name,name+"-pin",alias,gate)
    @After fun clean() {
        context.deleteSharedPreferences(name)
        context.deleteSharedPreferences(name+"-pin")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null);deleteEntry(alias);deleteEntry(alias+".ops") }
    }
    @Test fun concurrentOwnersCannotRecoverOrMutateLiveRound() = runBlocking {
        val a=repo();val b=repo()
        val boots=coroutineScope { listOf(async { a.initialize() },async { b.initialize() }).map { it.await() } }
        assertEquals(1,boots.count { it.isSuccess })
        val first=if(boots[0].isSuccess) a else b
        val second=if(first===a) b else a
        assertTrue(boots.single { it.isFailure }.exceptionOrNull() is StudioSessionOccupied)
        val boot=boots.single { it.isSuccess }.getOrThrow()
        val event=boot.library.active
        val label=event.wheel.segments.first().label
        val record=RoundRecord(event.wheel.title,label,10,event.id,"first")
        assertTrue(first.begin(record))
        assertFalse(second.save(boot.library))
        assertFalse(second.begin(record.copy(roundId="other")))
        assertFalse(second.recover().ok)
        assertFalse(second.finish(record.roundId).ok)
        assertFalse(first.recover().ok)
        assertFalse(first.save(boot.library))
        assertFalse(first.writeDraft(event,null))
        assertTrue(first.eventCommand(event.id,EventCommand.Close(11)).isFailure)
        assertEquals(RoundStatus.PENDING,first.operations(event.id).getOrThrow().winners.single().round.status)
        first.releaseSession()
        val recovered=second.initialize().getOrThrow()
        assertEquals(RoundStatus.RECOVERED,recovered.operations.winners.single().round.status)
        assertEquals(record.copy(status=RoundStatus.RECOVERED),recovered.history.single())
        assertFalse(first.finish(record.roundId).ok)
        assertTrue(second.recover().ok)
        assertEquals(1,second.operations(event.id).getOrThrow().winners.size)
        second.releaseSession()
    }
    @Test fun failedCommitPoisonsAllAdaptersEvenWhenMemoryChanged() = runBlocking {
        var fail=false
        var attempts=0
        val gate=StorageWriteGate { editor ->
            attempts++
            val written=editor.commit()
            written && !fail
        }
        val first=repo(gate)
        val boot=first.initialize().getOrThrow()
        val event=boot.library.active
        val edited=event.copy(wheel=event.wheel.copy(title="No confirmado"))
        fail=true
        assertFalse(first.save(EventLibrary(listOf(edited),edited.id)))
        assertTrue(first.storageFailure.value)
        val count=attempts
        assertTrue(first.operations(event.id).isFailure)
        assertFalse(first.writeDraft(event,null))
        assertTrue(first.cleanup(boot.library).isFailure)
        assertFalse(first.begin(RoundRecord(event.wheel.title,event.wheel.segments.first().label,1,event.id,"r")))
        assertEquals(count,attempts)
        first.releaseSession()
        assertTrue(repo().initialize().exceptionOrNull() is StorageUnconfirmed)
    }
    @Test fun rejectedValidationDoesNotPoisonStorageButFailedDraftAndOperationsDo() {
        var fail=false
        val gate=StorageWriteGate { editor -> editor.commit() && !fail }
        val show=ShowStore(prefs,gate)
        val operations=EventOperationsStore(prefs,EventOperationsVault(alias+".ops"),gate)
        val event=show.library().active
        assertFalse(show.writeDraft(ShowStore.newEvent("Otro"),null))
        assertFalse(gate.unconfirmed)
        val gift=EventGift("g",event.wheel.segments.first().label,1)
        assertTrue(operations.apply(event.id,EventCommand.AddGift(gift),emptyList()) is OperationResult.Saved)
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),operations.apply(event.id,EventCommand.AddGift(gift),emptyList()))
        assertFalse(gate.unconfirmed)
        fail=true
        val changed=event.copy(wheel=event.wheel.copy(title="Borrador"))
        assertFalse(show.writeDraft(event,EditorDraft(event,changed.wheel.title,changed)))
        assertTrue(gate.unconfirmed)
        assertTrue(runCatching { operations.read(event.id) }.isFailure)
        assertFalse(show.confirmLibrary(EventLibrary(listOf(event),event.id)))
    }
    @Test fun failedOperationsCommitBlocksLibraryAndJournal() {
        var fail=false
        val gate=StorageWriteGate { editor -> editor.commit() && !fail }
        val show=ShowStore(prefs,gate)
        val operations=EventOperationsStore(prefs,EventOperationsVault(alias+".ops"),gate)
        val event=show.library().active
        fail=true
        val result=runCatching { operations.apply(event.id,EventCommand.Register(FreeParticipant("p","Ana")),emptyList()) }
        assertTrue(result.isFailure)
        assertTrue(gate.unconfirmed)
        assertTrue(runCatching { show.library() }.isFailure)
        assertFalse(show.beginRound(RoundRecord(event.wheel.title,event.wheel.segments.first().label,1,event.id,"r")))
    }
    @Test fun stalePlanCannotBeginEvenWhenLabelStillExists() = runBlocking {
        val repository=repo()
        val boot=repository.initialize().getOrThrow()
        val event=boot.library.active
        val before=checkNotNull(boot.operations.drawPlan(event.wheel))
        val edited=event.copy(wheel=event.wheel.copy(segments=event.wheel.segments.reversed()))
        assertTrue(repository.save(EventLibrary(listOf(edited),edited.id)))
        val row=RoundRecord(event.wheel.title,event.wheel.segments.first().label,1,event.id,"r")
        assertFalse(repository.beginPlanned(row,null,before))
        assertTrue(repository.operations(event.id).getOrThrow().winners.isEmpty())
        val after=checkNotNull(repository.operations(event.id).getOrThrow().drawPlan(edited.wheel))
        assertTrue(repository.beginPlanned(row,null,after))
        assertTrue(repository.finish("r").ok)
        repository.releaseSession()
    }
    @Test fun mismatchedArchiveAndJournalBlockRecoveryWithoutChangingRecords() = runBlocking {
        val first=repo()
        val boot=first.initialize().getOrThrow()
        val event=boot.library.active
        val entry=RoundRecord(event.wheel.title,event.wheel.segments.first().label,1,event.id,"same-id")
        assertTrue(first.begin(entry));assertTrue(first.finish(entry.roundId).ok)
        first.releaseSession()
        val show=ShowStore(prefs)
        val conflicting=entry.copy(label="Etiqueta distinta")
        assertTrue(show.restoreEvent(boot.library,boot.library,listOf(conflicting)) { })
        val before=prefs.all.toMap()
        val second=repo()
        assertTrue(second.initialize().isFailure)
        assertTrue(second.storageFailure.value)
        assertEquals(before,prefs.all.toMap())
    }
    @Test fun archivedRoundIdCannotBeReusedAfterGlobalHistoryEvictsIt() = runBlocking {
        val repository=repo()
        val boot=repository.initialize().getOrThrow()
        val event=boot.library.active
        val record=RoundRecord(event.wheel.title,event.wheel.segments.first().label,1,event.id,"permanent-id")
        assertTrue(repository.begin(record));assertTrue(repository.finish(record.roundId).ok)
        val other=ShowStore.newEvent("Otro evento")
        val library=EventLibrary(listOf(event,other),other.id)
        assertTrue(repository.save(library))
        // Simulate rolling history eviction without deleting the per-event archive.
        val show=ShowStore(prefs)
        assertTrue(show.restoreEvent(library,library,emptyList()) { })
        val attempt=RoundRecord(other.wheel.title,other.wheel.segments.first().label,2,other.id,record.roundId)
        assertFalse(repository.begin(attempt))
        assertTrue(repository.operations(other.id).getOrThrow().winners.isEmpty())
        assertTrue(repository.begin(attempt.copy(roundId="new-id")))
        assertTrue(repository.finish("new-id").ok)
        repository.releaseSession()
    }
    @Test fun fullLibraryWithTenThousandArchivedResultsStillValidatesAndCommits() = runBlocking {
        val show=ShowStore(prefs)
        val operations=EventOperationsStore(prefs,EventOperationsVault(alias+".ops"))
        val events=List(20) { index ->
            val base=ShowStore.newEvent("Evento "+index)
            base.copy(wheel=base.wheel.copy(segments=List(60) { Segment("Premio "+it,0xFF123456) }))
        }
        val library=EventLibrary(events,events.first().id)
        assertTrue(show.confirmLibrary(library))
        val editor=prefs.edit()
        events.forEachIndexed { index,event ->
            val roster=List(500) { FreeParticipant("p"+it,"Persona "+it) }
            val gifts=List(60) { EventGift("g"+it,"Premio "+it,100) }
            val count=if(index==0) 499 else 500
            val winners=List(count) { i -> WinnerRound(RoundRecord(event.wheel.title,gifts[i%60].label,i.toLong(),event.id,"r-"+index+"-"+i),roster[i].id) }
            val deliveries=winners.mapIndexed { i,w -> GiftDelivery(w.round.roundId,gifts[i%60].id,roster[i].id,w.round.label,w.round.time) }
            operations.stageRestored(editor,EventOperations(event.id,gifts,roster,deliveries,winners=winners),false)
        }
        assertTrue(editor.commit())
        val repository=repo()
        try {
            val start=android.os.SystemClock.elapsedRealtimeNanos()
            val boot=repository.initialize().getOrThrow()
            val bootNanos=android.os.SystemClock.elapsedRealtimeNanos()-start
            assertEquals(20,boot.library.events.size)
            assertEquals(499,boot.operations.winners.size)
            val row=RoundRecord(library.active.wheel.title,"Premio 0",1001,library.activeId,"full-library-last")
            val beginStart=android.os.SystemClock.elapsedRealtimeNanos()
            assertTrue(repository.begin(row))
            val beginNanos=android.os.SystemClock.elapsedRealtimeNanos()-beginStart
            val finishStart=android.os.SystemClock.elapsedRealtimeNanos()
            val finished=repository.finish(row.roundId)
            val finishNanos=android.os.SystemClock.elapsedRealtimeNanos()-finishStart
            assertTrue(finished.ok)
            assertEquals(500,finished.operations?.winners?.size)
            assertEquals(row,finished.history.single())
            assertFalse(repository.begin(row.copy(roundId="extra")))
            assertEquals(500,repository.operations(events.last().id).getOrThrow().winners.size)
            android.util.Log.i("RuleteaPerf","synthetic_20_event_boot_ms="+bootNanos/1_000_000+
                " begin_ms="+beginNanos/1_000_000+" finish_ms="+finishNanos/1_000_000)
        } finally { repository.releaseSession() }
        val reopened=repo()
        try {
            assertEquals(500,reopened.initialize().getOrThrow().operations.winners.size)
        } finally { reopened.releaseSession() }
    }
}
