package pe.ruletea.engine

import kotlin.test.*

class EventOverviewTest {
    private val wheel=WheelConfig("Evento",listOf(Segment("A",0xFF123456),Segment("B",0xFF654321)),10)
    private fun record(id: String,label: String,time: Long,status: RoundStatus=RoundStatus.REVEALED)=RoundRecord("Evento",label,time,"e",id,status)
    @Test fun projectionsRetainArchivePriorityLegacyDeliveryAndTicketSearch() {
        val people=listOf(FreeParticipant("p1","Ana",true),FreeParticipant("p2","Luis"))
        val old=record("old","Anterior",1)
        val assigned=record("assigned","A",3)
        val recovered=record("rec","B",4,RoundStatus.RECOVERED)
        val pending=record("pending","B",5,RoundStatus.PENDING)
        val delivered=record("done","Anterior",2)
        val unassigned=record("free","B",6)
        val event=EventOperations("e",gifts=listOf(EventGift("g","A",4,retired=true,previousLabels=setOf("Anterior")),EventGift("b","B",1)),
            participants=people,deliveries=listOf(GiftDelivery("old","g","p1","Anterior",2),GiftDelivery("done","g","p2","Anterior",3)),
            winners=listOf(WinnerRound(assigned,"p2"),WinnerRound(recovered),WinnerRound(pending)))
        val view=EventOverview(event,listOf(assigned.copy(label="B"),delivered,unassigned,record("other","B",7).copy(eventId="other"),old.copy(roundId="")))
        assertEquals(listOf("free","pending","rec","assigned","done"),view.rounds.map { it.roundId })
        assertEquals("A",view.prize(assigned))
        assertEquals(WinnerState.ASSIGNED,view.state(assigned))
        assertEquals(WinnerState.PENDING,view.state(pending))
        assertEquals(WinnerState.RECOVERED,view.state(recovered))
        assertEquals(WinnerState.DELIVERED,view.state(delivered))
        assertEquals(WinnerState.UNASSIGNED,view.state(unassigned))
        assertEquals(listOf("free","assigned"),view.candidates.map { it.roundId })
        assertEquals(setOf("free","assigned"),view.candidateIds)
        assertEquals("g",view.availableGift(assigned)?.id)
        assertEquals("Luis",view.alias(view.participant(assigned)))
        assertEquals(listOf("assigned","done"),view.findRounds("02",null).map { it.roundId })
        assertEquals(listOf("assigned"),view.findRounds("luis",WinnerState.ASSIGNED).map { it.roundId })
        assertEquals(listOf("old"),view.findLegacyDeliveries("01",WinnerState.DELIVERED).map { it.roundId })
        assertEquals(listOf("old"),view.findLegacyDeliveries("ana",null).map { it.roundId })
        assertTrue(view.findLegacyDeliveries("",WinnerState.ASSIGNED).isEmpty())
        assertTrue(view.findRounds("no existe",null).isEmpty())
        assertEquals(null,view.alias("missing"))
    }
    @Test fun mixedSelectionIsNotAnAwardAndExhaustedGiftCannotBeDeliveredAgain() {
        val people=listOf(FreeParticipant("p1","Ana"),FreeParticipant("p2","Luis"))
        val event=EventOperations("e",participants=people,gifts=listOf(EventGift("g","A",1)),drawRules=DrawRules(DrawMode.MIXED))
        val first=checkNotNull(event.drawPlan(wheel))
        val option=first.options.first()
        val chosen=record("person",option.recordLabel,1,RoundStatus.PENDING)
        val selected=event.startWinner(chosen,null,first.selection(option.recordLabel)).capture(chosen.copy(status=RoundStatus.REVEALED))
        val plan=checkNotNull(selected.drawPlan(wheel))
        val award=record("award","A",2,RoundStatus.PENDING)
        val won=selected.startWinner(award,null,plan.selection("A")).capture(award.copy(status=RoundStatus.REVEALED))
        val view=EventOverview(won,emptyList())
        assertEquals(WinnerState.MIXED_PERSON,view.state(view.rounds.last()))
        assertNull(view.prize(view.rounds.last()))
        assertEquals(listOf("award"),view.candidates.map { it.roundId })
        val done=assertIs<OperationResult.Saved>(won.apply(EventCommand.Deliver("award","g","p1",3))).value
        val after=EventOverview(done,listOf(record("later","A",4)))
        assertEquals(WinnerState.DELIVERED,after.state(after.rounds.first { it.roundId=="award" }))
        assertTrue(after.candidates.isEmpty())
        assertNull(after.availableGift(after.rounds.first()))
        assertEquals(listOf("award","person"),after.findRounds("1",null).filter { it.roundId!="later" }.map { it.roundId })
    }
}
