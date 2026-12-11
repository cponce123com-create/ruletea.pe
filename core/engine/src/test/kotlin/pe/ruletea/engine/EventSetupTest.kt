package pe.ruletea.engine

import kotlin.test.*

class EventSetupTest {
    private val wheel=WheelConfig("Evento",listOf(Segment("A",0xFF123456),Segment("B",0xFF654321)),10)
    @Test fun setupChecksModePrizeAndPeopleWithoutChangingDrawRules() {
        val base=EventOperations("e",drawRules=DrawRules(DrawMode.NUMBERS,"A"))
        assertNull(base.setupIssue(SetupStep.MODE,wheel))
        assertNull(base.setupIssue(SetupStep.PRIZES,wheel))
        assertEquals(SetupIssue.NO_PEOPLE,base.setupIssue(SetupStep.PEOPLE,wheel))
        assertEquals(SetupIssue.ONE_PERSON,base.copy(participants=listOf(FreeParticipant("a","Ana"))).setupIssue(SetupStep.PEOPLE,wheel))
        val many=base.copy(participants=List(61) { FreeParticipant("p"+it,"Persona "+it) })
        assertEquals(SetupIssue.TOO_MANY,many.setupIssue(SetupStep.REVIEW,wheel))
        val ready=many.copy(participants=many.participants.take(2))
        assertNull(ready.setupIssue(SetupStep.REVIEW,wheel))
        assertEquals(SetupIssue.FIXED_PRIZE,ready.copy(gifts=listOf(EventGift("g","A",1,retired=true))).setupIssue(SetupStep.PRIZES,wheel))
        assertEquals(SetupIssue.CLOSED,ready.copy(closedAt=1).setupIssue(SetupStep.MODE,wheel))
        val prizes=EventOperations("e")
        assertNull(prizes.setupIssue(SetupStep.PEOPLE,wheel))
        assertNull(prizes.setupIssue(SetupStep.REVIEW,wheel))
        assertEquals(SetupIssue.PRIZE_SLOTS,prizes.copy(gifts=listOf(EventGift("g","A",1,retired=true))).setupIssue(SetupStep.PRIZES,wheel))
    }
    @Test fun journalAndMixedCapacityRemainAuthoritative() {
        val base=EventOperations("e")
        val pending=base.startWinner(RoundRecord("Evento","A",1,"e","pending",RoundStatus.PENDING),null,null)
        assertEquals(SetupIssue.PENDING,pending.setupIssue(SetupStep.MODE,wheel))
        val archive=List(EventOperations.WINNER_LIMIT) { i ->
            WinnerRound(RoundRecord("Evento","A",1,"e","r"+i,RoundStatus.REVEALED))
        }
        assertEquals(SetupIssue.ARCHIVE_FULL,base.copy(winners=archive).setupIssue(SetupStep.REVIEW,wheel))
        val mixed=base.copy(winners=archive.dropLast(1),participants=listOf(FreeParticipant("p","Ana"),FreeParticipant("q","Luis")),drawRules=DrawRules(DrawMode.MIXED))
        assertEquals(SetupIssue.PLAN_UNAVAILABLE,mixed.setupIssue(SetupStep.REVIEW,wheel))
    }
}
