package pe.ruletea.engine

import kotlin.test.*

class DrawModesTest {
    private val wheel=WheelConfig("Evento",listOf(Segment("Regalo",0xFF123456),Segment("Canasta",0xFF654321)),10)
    private val people=listOf(FreeParticipant("a","Ana"),FreeParticipant("b","Ana"))
    private fun ops(mode:DrawMode)=EventOperations("e",participants=people,drawRules=DrawRules(mode,
        if(mode==DrawMode.PARTICIPANTS || mode==DrawMode.NUMBERS) "Regalo" else null))
    private fun start(value:EventOperations,id:String,index:Int):EventOperations {
        val plan=checkNotNull(value.drawPlan(wheel))
        val label=plan.options[index].recordLabel
        return value.startWinner(RoundRecord("Evento",label,1,"e",id,RoundStatus.PENDING),null,plan.selection(label))
    }
    private fun end(value:EventOperations,status:RoundStatus=RoundStatus.REVEALED)=
        value.capture(value.winners.last().round.copy(status=status))
    @Test fun participantAndNumberModesPreserveIdentityWithoutExposingNamesInJournal() {
        for(mode in listOf(DrawMode.PARTICIPANTS,DrawMode.NUMBERS)) {
            val base=ops(mode).copy(gifts=listOf(EventGift("g","Regalo",1)))
            val plan=checkNotNull(base.drawPlan(wheel))
            assertEquals(2,plan.options.size)
            assertEquals(listOf(1,2),plan.options.map { it.ticket })
            val result=end(start(base,"r",1))
            val winner=result.winners.single()
            assertEquals("b",winner.participantId)
            assertEquals("Regalo",winner.prizeLabel)
            assertFalse(winner.round.label.contains("Ana"))
            assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),result.apply(EventCommand.Deliver("r","g","a",2)))
            assertIs<OperationResult.Saved>(result.apply(EventCommand.Deliver("r","g","b",2)))
        }
    }
    @Test fun mixedLinksBothStagesAndNeverRedrawsInterruptedPrize() {
        val first=end(start(ops(DrawMode.MIXED),"a",1))
        assertNotNull(first.awaitingMixedPrize())
        assertEquals(DrawKind.MIXED_PRIZE,first.drawPlan(wheel)?.kind)
        assertEquals(OperationResult.Rejected(OperationError.ROUND),first.apply(EventCommand.Close(2)))
        val second=start(first,"b",0)
        val recovered=end(second,RoundStatus.RECOVERED)
        assertEquals("b",recovered.winners.last().participantId)
        assertEquals("a",recovered.winners.last().linkedRoundId)
        assertNull(recovered.awaitingMixedPrize())
        assertEquals(DrawKind.MIXED_PERSON,recovered.drawPlan(wheel)?.kind)
        assertNull(recovered.confirmedRound("b",emptyList()))
        val confirmed=end(second)
        assertEquals("Regalo",confirmed.winners.last().prizeLabel)
        assertNull(confirmed.awaitingMixedPrize())
    }
    @Test fun rosterAndFixedPrizeAreValidated() {
        assertNull(ops(DrawMode.NUMBERS).copy(participants=people.take(1)).drawPlan(wheel))
        assertNull(ops(DrawMode.NUMBERS).drawPlan(wheel.copy(segments=listOf(Segment("Otro",0xFF123456),Segment("Otro 2",0xFF654321)))))
        assertEquals(DrawKind.PRIZE,EventOperations("e").drawPlan(wheel)?.kind)
    }
}
