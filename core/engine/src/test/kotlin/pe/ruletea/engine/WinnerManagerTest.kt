package pe.ruletea.engine

import kotlin.test.*

class WinnerManagerTest {
    private val person=FreeParticipant("p","Ana")
    private val other=FreeParticipant("q","Otra")
    private val gift=EventGift("g","Regalo",2)
    private fun round(id:String,status:RoundStatus=RoundStatus.REVEALED)=RoundRecord("Evento","Regalo",1,"e",id,status)
    private fun saved(result:OperationResult)=assertIs<OperationResult.Saved>(result).value

    @Test fun priorParticipantIsSavedBeforeAndAfterReveal() {
        val pending=EventOperations("e").startWinner(round("r",RoundStatus.PENDING),person)
        assertEquals(person.id,pending.winners.single().participantId)
        assertFalse(pending.canCapture("new"))
        assertEquals(OperationResult.Rejected(OperationError.ROUND),pending.apply(EventCommand.Close(2)))
        val confirmed=pending.capture(round("r"))
        assertEquals(person.id,confirmed.winners.single().participantId)
        assertEquals(confirmed,confirmed.capture(round("r")))
        assertTrue(confirmed.canCapture("new"))
    }

    @Test fun assignmentSurvivesHistoryEvictionAndDoesNotDeliver() {
        val base=EventOperations("e",gifts=listOf(gift)).capture(round("r"))
        val command=EventCommand.AssignWinner("r",person)
        val assigned=saved(base.apply(command))
        assertEquals(person.id,assigned.winners.single().participantId)
        assertEquals(2,assigned.available(gift))
        assertEquals(assigned,saved(assigned.apply(command)))
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),assigned.apply(EventCommand.AssignWinner("r",other)))
        val withOther=saved(assigned.apply(EventCommand.Register(other)))
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),withOther.apply(EventCommand.Deliver("r","g","q",2)))
        val delivered=saved(withOther.apply(EventCommand.Deliver("r","g","p",2)))
        assertEquals(1,delivered.available(gift))
        assertEquals(1,delivered.deliveries.size)
        assertFalse(delivered.report("Evento").flatten().contains("Ana"))
    }

    @Test fun recoveryAndLimitDoNotProduceFalseWinners() {
        val recovered=EventOperations("e").startWinner(round("r",RoundStatus.PENDING),person)
            .capture(round("r",RoundStatus.RECOVERED))
        assertNull(recovered.confirmedRound("r",emptyList()))
        assertEquals(OperationResult.Rejected(OperationError.ROUND),recovered.apply(EventCommand.AssignWinner("r",person)))
        val full=EventOperations("e",winners=List(EventOperations.WINNER_LIMIT){ WinnerRound(round("r"+it)) })
        assertFalse(full.canCapture("new"))
        assertFailsWith<IllegalArgumentException> { full.capture(round("new")) }
        assertEquals(full,full.capture(round("r0")))
    }
}
