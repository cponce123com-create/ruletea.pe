package pe.ruletea.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test
import pe.ruletea.engine.*

class StageRoundSessionTest {
    @Test fun durableSelectionSurvivesDetachedUiAndFinishesExactlyOnce() {
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Unconfined)
        try {
            var now=1000L;var selections=0;var writes=0;var finishes=0
            var stored: ResultEntry?=null
            val began=CompletableDeferred<Boolean>();val ended=CompletableDeferred<Boolean>()
            val settings=ShowStore.newEvent()
            val plan=checkNotNull(EventOperations(settings.id).drawPlan(settings.wheel))
            val session=StageRoundSession(scope,{record,_ -> writes++;stored=record;began.await()},
                { id -> assertEquals("round",id);finishes++;ended.await() },{now},{10L},
                PrepareRound(WheelSelector { selections++;1 }),{"round"})
            session.open(plan)
            assertTrue(session.start(settings.id,plan,null,false))
            assertFalse(session.start(settings.id,plan,null,false))
            assertTrue(session.confirmingState.value)
            now+=200_000;session.advance()
            assertNull(session.selectedState.value);assertEquals(0,finishes)
            began.complete(true)
            // Simulate no frame callbacks while the Activity is recreated.
            now+=200_000;session.advance();session.advance()
            assertEquals(1,writes);assertEquals(1,selections);assertEquals(1,finishes)
            assertNull(session.selectedState.value)
            ended.complete(true)
            assertEquals(1,session.selectedState.value)
            assertEquals(plan.options[1].recordLabel,stored?.label)
            assertEquals(ShowPhase.REVEAL,session.phaseState.value)
            assertTrue(session.takeCue(ShowPhase.REVEAL));assertFalse(session.takeCue(ShowPhase.REVEAL))
            now+=200_000;session.advance()
            assertFalse(session.runningState.value);assertEquals(1,finishes)
        } finally { scope.cancel() }
    }
    @Test fun failedStorageNeverPublishesResultOrAllowsAnotherStart() {
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Unconfined)
        try {
            val settings=ShowStore.newEvent()
            val plan=checkNotNull(EventOperations(settings.id).drawPlan(settings.wheel))
            val session=StageRoundSession(scope,{_,_->false},{error("must not finish")},{1000L},{1L})
            session.open(plan)
            assertTrue(session.start(settings.id,plan,null,false))
            assertFalse(session.runningState.value);assertNotNull(session.errorState.value);assertNull(session.selectedState.value)
            assertFalse(session.start(settings.id,plan,null,false))
        } finally { scope.cancel() }
    }
    @Test fun oneHundredTwentyRoundsKeepAngleAndDurableLedgerAligned() {
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Unconfined)
        try {
            val base=ShowStore.newEvent()
            val settings=base.copy(wheel=base.wheel.copy(durationSeconds=10,
                segments=List(60) { Segment("Premio "+it,0xFF123456) }))
            val plan=checkNotNull(EventOperations(settings.id).drawPlan(settings.wheel))
            var time=1000L;var picks=0;var begins=0;var finishes=0;var next=0
            var ledger=RoundLedger(emptyList())
            val session=StageRoundSession(scope,{record,_ ->
                begins++;ledger=checkNotNull(ledger.begin(record));true
            },{id ->
                finishes++;ledger=checkNotNull(ledger.complete(id));true
            },{time},{time},PrepareRound(WheelSelector { (picks++ % 60) }),{"stress-"+(++next)})
            session.open(plan)
            repeat(120) { i ->
                assertTrue(session.start(settings.id,plan,null,i%2==0))
                assertFalse(session.start(settings.id,plan,null,false))
                assertNotNull(ledger.pending)
                assertNull(session.selectedState.value)
                time+=20_000;session.advance()
                assertEquals(i%60,session.selectedState.value)
                assertEquals(i%60,WheelEngine.indexAtPointer(session.angleState.value,60))
                assertNull(ledger.pending)
                assertEquals("Premio "+i%60,ledger.history.first().label)
                time+=20_000;session.advance()
                assertFalse(session.runningState.value)
            }
            assertEquals(120,picks);assertEquals(120,begins);assertEquals(120,finishes)
            assertEquals(100,ledger.history.size)
            assertEquals(100,ledger.history.map { it.roundId }.distinct().size)
            assertEquals("stress-120",ledger.history.first().roundId)
        } finally { scope.cancel() }
    }
}
