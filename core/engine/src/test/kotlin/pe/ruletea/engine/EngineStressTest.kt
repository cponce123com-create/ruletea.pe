package pe.ruletea.engine

import kotlin.test.*
import kotlin.random.Random

/** Deterministic invariant stress tests, not a statistical certification or FPS benchmark. */
class EngineStressTest {
    @Test fun oneHundredThousandTargetAnglesAlwaysResolveToSelectedSegment() {
        val random=Random(20261210)
        repeat(100_000) {
            val count=random.nextInt(2,61)
            val selected=random.nextInt(count)
            val angle=random.nextFloat()*720f-360f
            val turns=random.nextInt(1,21)
            val target=WheelEngine.targetAngle(angle,count,selected,turns)
            assertTrue(target>angle)
            assertEquals(selected,WheelEngine.indexAtPointer(target,count))
        }
    }
    @Test fun everyConfiguredDurationHasMonotonicMotionAndExactBoundaries() {
        for(seconds in 10..90) {
            val timing=ShowTiming.of(seconds)
            val timeline=PresentationTimeline(timing)
            val lengths=listOf(timing.intro,timing.launch,timing.cruise,timing.brake,timing.reveal,timing.celebration)
            var boundary=0L
            for((index,length) in lengths.withIndex()) {
                assertTrue(length>0)
                assertEquals(ShowPhase.entries[index],timeline.frame(boundary).phase)
                assertEquals(0f,timeline.frame(boundary).phaseProgress)
                assertEquals(ShowPhase.entries[index],timeline.frame(boundary+length-1).phase)
                boundary+=length
            }
            assertEquals(seconds*1000L,boundary)
            assertEquals(ShowPhase.COMPLETE,timeline.frame(boundary).phase)
            assertEquals(0f,timeline.wheelFraction(-1))
            assertEquals(1f,timeline.wheelFraction(boundary))
            var previous=0f
            for(t in 0..1000) {
                val next=timeline.wheelFraction(boundary*t/1000L)
                assertTrue(next in 0f..1f && next+0.000001f>=previous)
                previous=next
            }
        }
    }
    @Test fun tenThousandRoundsRemainBoundedAndInterruptedOutcomesAreNeverRedrawn() {
        var ledger=RoundLedger(emptyList())
        repeat(10_000) { index ->
            val round=RoundRecord("Demo","Casilla "+index,index.toLong(),"event","round-"+index)
            ledger=checkNotNull(ledger.begin(round))
            assertNull(ledger.begin(round.copy(roundId="another")))
            assertNull(ledger.complete("wrong"))
            ledger=if(index%7==0) ledger.recover() else checkNotNull(ledger.complete(round.roundId))
            assertEquals(round.label,ledger.history.first().label)
            assertEquals(if(index%7==0) RoundStatus.RECOVERED else RoundStatus.REVEALED,ledger.history.first().status)
            assertNull(ledger.pending)
            assertNull(ledger.begin(round))
            assertTrue(ledger.history.size<=RoundLedger.LIMIT)
        }
        assertEquals(100,ledger.history.size)
        assertEquals("round-9900",ledger.history.last().roundId)
    }
    @Test fun fullEventInventoryRetainsFiveHundredUniqueDeliveries() {
        var operations=EventOperations("event",listOf(EventGift("gift","Regalo",500)),
            List(500){FreeParticipant("person-"+it,"Alias "+it)})
        val gift=operations.gifts.single()
        repeat(500) { index ->
            val round=RoundRecord("Demo",gift.label,index.toLong(),"event","round-"+index)
            val result=operations.apply(EventCommand.Deliver(round.roundId,gift.id,"person-"+index,index.toLong()),listOf(round))
            operations=assertIs<OperationResult.Saved>(result).value
            assertEquals(499-index,operations.available(gift))
        }
        assertEquals(500,operations.deliveries.map { it.roundId }.distinct().size)
        assertEquals(1003,operations.report("Demo").size)
        val extra=RoundRecord("Demo",gift.label,500L,"event","extra")
        assertEquals(OperationResult.Rejected(OperationError.LIMIT),
            operations.apply(EventCommand.Deliver(extra.roundId,gift.id,"person-0",500),listOf(extra)))
    }
}
