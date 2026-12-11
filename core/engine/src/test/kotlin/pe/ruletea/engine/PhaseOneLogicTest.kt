package pe.ruletea.engine

import kotlin.test.*

class PhaseOneLogicTest {
    private val wheel=WheelConfig("Evento",listOf(Segment("Regalo",0xFF123456),Segment("Canasta",0xFF654321),Segment("Sorpresa",0xFF234567)),10)
    private fun EventOperations.saved(command:EventCommand,history:List<RoundRecord> = emptyList()) =
        assertIs<OperationResult.Saved>(apply(command,history)).value
    private fun start(value:EventOperations,id:String,ticket:Int):EventOperations {
        val plan=checkNotNull(value.drawPlan(wheel))
        val option=plan.options.first { it.ticket==ticket }
        return value.startWinner(RoundRecord("Evento",option.recordLabel,1,"e",id,RoundStatus.PENDING),null,plan.selection(option.recordLabel))
    }
    private fun end(value:EventOperations,status:RoundStatus=RoundStatus.REVEALED) =
        value.capture(value.winners.last().round.copy(status=status))
    private fun people(n:Int)=List(n) { FreeParticipant("p"+(it+1),"Persona "+(it+1)) }
    @Test fun eligibilityNotRosterSizeLimitsWheelAndOriginalTicketsNeverMove() {
        val rules=DrawRules(DrawMode.NUMBERS,"Regalo")
        val original=EventOperations("e",participants=people(62),drawRules=rules)
        assertNull(original.drawPlan(wheel))
        val edited=original.saved(EventCommand.EditParticipant("p62","Ana"))
            .saved(EventCommand.SetParticipantRetired("p1",true))
            .saved(EventCommand.SetParticipantRetired("p2",true))
        val plan=checkNotNull(edited.drawPlan(wheel))
        assertEquals(62,edited.participants.size)
        assertEquals(60,plan.options.size)
        assertEquals((3..62).toList(),plan.options.map { it.ticket })
        assertEquals("62",plan.wheel.segments.last().label)
        val won=end(start(edited,"win",62))
        assertEquals("p62",won.winners.last().participantId)
        assertEquals(62,won.winners.last().ticket)
        assertFalse(won.eligibleParticipants().any { it.value.id=="p62" })
        assertEquals(59,won.eligibleParticipants().size)
        val registered=won.saved(EventCommand.Register(FreeParticipant("p63","Nueva")))
        assertEquals(60,registered.eligibleParticipants().size)
        assertEquals(63,registered.drawPlan(wheel)?.options?.last()?.ticket)
        assertEquals("Ana",registered.participants[61].alias)
        val active=registered.saved(EventCommand.SetParticipantRetired("p1",false))
        assertEquals(61,active.eligibleParticipants().size)
        assertNull(active.drawPlan(wheel))
        assertEquals(OperationResult.Rejected(OperationError.INVALID),active.apply(EventCommand.EditParticipant("p62"," ")))
        assertEquals(OperationResult.Rejected(OperationError.MISSING),active.apply(EventCommand.SetParticipantRetired("missing",true)))
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),active.apply(EventCommand.Register(FreeParticipant("p1","Otra"))))
    }
    @Test fun lastEligibleIsBlockedRecoveredNotExcludedAndRepeatRuleIsExplicit() {
        for(mode in listOf(DrawMode.PARTICIPANTS,DrawMode.NUMBERS)) {
            val base=EventOperations("e",participants=people(2),drawRules=DrawRules(mode,"Regalo"))
            assertTrue(base.drawRules.excludeWinners)
            val interrupted=end(start(base,"interrupted",1),RoundStatus.RECOVERED)
            assertEquals(2,interrupted.eligibleParticipants().size)
            val won=end(start(interrupted,"confirmed",1))
            assertEquals(setOf("p1"),won.confirmedWinnerIds())
            assertEquals(listOf(2),won.eligibleParticipants().map { it.index+1 })
            assertNull(won.drawPlan(wheel))
            val repeat=won.saved(EventCommand.SetDrawRules(won.drawRules.copy(excludeWinners=false)))
            assertEquals(listOf(1,2),repeat.drawPlan(wheel)?.options?.map { it.ticket })
            assertEquals(1,end(start(repeat,"repeat",1)).winners.last().ticket)
            assertNull(won.saved(EventCommand.SetParticipantRetired("p2",true)).drawPlan(wheel))
        }
    }
    @Test fun mixedFinishesOriginalParticipantEvenIfRetiredAndExcludesOnlyAwardedWinner() {
        val base=EventOperations("e",participants=people(3),drawRules=DrawRules(DrawMode.MIXED))
        val first=end(start(base,"person",2))
        assertNotNull(first.awaitingMixedPrize())
        assertTrue(first.confirmedWinnerIds().isEmpty())
        val retired=first.saved(EventCommand.SetParticipantRetired("p2",true))
        val plan=checkNotNull(retired.drawPlan(wheel))
        assertEquals(DrawKind.MIXED_PRIZE,plan.kind)
        assertTrue(plan.options.all { it.ticket==2 && it.participantId=="p2" })
        val pending=start(retired,"prize",2)
        val confirmed=end(pending)
        assertEquals(setOf("p2"),confirmed.confirmedWinnerIds())
        assertEquals(listOf(1,3),confirmed.drawPlan(wheel)?.options?.map { it.ticket })
        val recovered=end(pending,RoundStatus.RECOVERED).saved(EventCommand.SetParticipantRetired("p2",false))
        assertEquals(listOf(1,2,3),recovered.drawPlan(wheel)?.options?.map { it.ticket })
    }
    @Test fun editsPreserveDeliveryLabelsAndRetirementExcludesOnlyNewDraws() {
        val gift=EventGift("g","Regalo",3)
        val base=EventOperations("e",gifts=listOf(gift),participants=people(2))
        val one=RoundRecord("Evento","Regalo",1,"e","old")
        val two=one.copy(roundId="old-2")
        val delivered=base.saved(EventCommand.Deliver("old","g","p1",2),listOf(one,two))
        assertTrue(delivered.giftRenameConflicts(wheel,"g","Canasta"))
        assertFalse(delivered.giftRenameConflicts(wheel,"g","Regalo"))
        assertFalse(delivered.giftRenameConflicts(wheel,"g","Premio grande"))
        val edited=delivered.saved(EventCommand.EditGift("g","Premio grande",4))
        assertEquals("Regalo",edited.deliveries.single().resultLabel)
        assertEquals(setOf("Regalo"),edited.gifts.single().previousLabels)
        assertEquals("Premio grande",edited.drawPlan(wheel)?.wheel?.segments?.first()?.label)
        val retired=edited.saved(EventCommand.SetGiftRetired("g",true))
        assertEquals(listOf("Canasta","Sorpresa"),retired.drawPlan(wheel)?.options?.map { it.recordLabel })
        val completed=retired.saved(EventCommand.Deliver("old-2","g","p2",3),listOf(one,two))
        assertEquals(listOf("Regalo","Regalo"),completed.deliveries.map { it.resultLabel })
        assertEquals(2,completed.available(completed.gifts.single()))
        assertEquals(OperationResult.Rejected(OperationError.STOCK),completed.apply(EventCommand.EditGift("g","Regalo",1)))
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),completed.apply(EventCommand.AddGift(EventGift("other","Regalo",1))))
        assertEquals(OperationResult.Rejected(OperationError.INVALID),completed.apply(EventCommand.SetDrawRules(DrawRules(DrawMode.NUMBERS,"Regalo"))))
        val back=completed.saved(EventCommand.SetGiftRetired("g",false))
            .saved(EventCommand.EditGift("g","Regalo",4))
        assertEquals(setOf("Premio grande"),back.gifts.single().previousLabels)
        assertEquals("Regalo",back.drawPlan(wheel)?.options?.first()?.recordLabel)
        assertEquals(OperationResult.Rejected(OperationError.MISSING),back.apply(EventCommand.SetGiftRetired("absent",true)))
        assertEquals(OperationResult.Rejected(OperationError.INVALID),back.apply(EventCommand.EditGift("g","\n",4)))
    }
    @Test fun fixedPrizeRenamingAndRetirementUseStableCatalogIdentity() {
        val base=EventOperations("e",gifts=listOf(EventGift("g","Regalo",3)),participants=people(2),drawRules=DrawRules(DrawMode.NUMBERS,"Regalo"))
        val changed=base.saved(EventCommand.EditGift("g","Nuevo",3))
        assertEquals("Nuevo",changed.drawPlan(wheel)?.fixedPrize)
        assertEquals("Nuevo",end(start(changed,"win",1)).winners.single().prizeLabel)
        assertNull(changed.saved(EventCommand.SetGiftRetired("g",true)).drawPlan(wheel))
        val pending=start(changed,"pending",2)
        assertEquals(OperationResult.Rejected(OperationError.ROUND),pending.apply(EventCommand.EditParticipant("p1","Nuevo")))
        assertFailsWith<IllegalArgumentException> {
            changed.saved(EventCommand.SetParticipantRetired("p1",true)).startWinner(
                RoundRecord("Evento","Número 01",1,"e","forged",RoundStatus.PENDING),null,DrawSelection(DrawKind.NUMBER,"p1",1,"Nuevo"))
        }
    }
}
