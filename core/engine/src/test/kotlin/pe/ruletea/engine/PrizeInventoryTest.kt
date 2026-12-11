package pe.ruletea.engine

import kotlin.test.*

class PrizeInventoryTest {
    private val photo="a".repeat(64)
    private val custom="b".repeat(64)
    private val wheel=WheelConfig("Evento",listOf(Segment("Canasta",0xFF123456),Segment("Canasta",0xFF654321,custom),
        Segment("Otro",0xFF234567),Segment("Sorpresa",0xFF345678)),10)
    private val gift=EventGift("g","Canasta",1,photo)
    private val people=listOf(FreeParticipant("p","Ana"),FreeParticipant("q","Luis"))
    private fun EventOperations.saved(command: EventCommand): EventOperations=assertIs<OperationResult.Saved>(apply(command)).value
    private fun record(id: String,label: String="Canasta",status: RoundStatus=RoundStatus.REVEALED)=RoundRecord("Evento",label,1,"e",id,status)
    private fun start(ops: EventOperations,id: String,index: Int): EventOperations {
        val plan=checkNotNull(ops.drawPlan(wheel))
        val option=plan.options[index]
        return ops.startWinner(record(id,option.recordLabel,RoundStatus.PENDING),null,plan.selection(option.recordLabel))
    }
    private fun EventOperations.complete(status: RoundStatus=RoundStatus.REVEALED)=capture(winners.last().round.copy(status=status))
    @Test fun reservationIsDurableAndDeliveryDoesNotConsumeTwice() {
        val base=EventOperations("e",gifts=listOf(gift),participants=people)
        val initial=checkNotNull(base.drawPlan(wheel))
        assertEquals(listOf(photo,custom,null,null),initial.wheel.segments.map { it.imageId })
        assertEquals(wheel.segments[0].imageId,null)
        val pending=start(base,"r",0)
        assertEquals(PrizeStock(1,0,1,0),pending.stock(gift))
        assertNull(pending.drawPlan(wheel))
        assertFailsWith<IllegalArgumentException> { pending.startWinner(record("second",status=RoundStatus.PENDING),null) }
        val revealed=pending.complete()
        assertEquals(PrizeStock(1,0,0,1),revealed.stock(gift))
        assertEquals(listOf("Otro","Sorpresa"),revealed.drawPlan(wheel)?.options?.map { it.recordLabel })
        assertFailsWith<IllegalArgumentException> { revealed.startWinner(record("forged",status=RoundStatus.PENDING),null) }
        assertEquals(revealed,revealed.capture(revealed.winners.single().round))
        val done=revealed.saved(EventCommand.Deliver("r","g","p",2))
        assertEquals(PrizeStock(1,1,0,0),done.stock(gift))
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),done.apply(EventCommand.Deliver("r","g","p",3)))
        val reopened=done.saved(EventCommand.SetQuantity("g",2))
        assertEquals(1,reopened.stock(reopened.gifts.single()).availableForDraw)
        assertEquals(4,reopened.drawPlan(wheel)?.options?.size)
        val recovered=pending.complete(RoundStatus.RECOVERED)
        assertEquals(1,recovered.stock(gift).availableForDraw)
        assertEquals(4,recovered.drawPlan(wheel)?.options?.size)
    }
    @Test fun fixedAndMixedModesRespectStockAndOriginalTickets() {
        for(mode in listOf(DrawMode.PARTICIPANTS,DrawMode.NUMBERS)) {
            val base=EventOperations("e",gifts=listOf(gift),participants=people,drawRules=DrawRules(mode,"Canasta",false))
            val plan=checkNotNull(base.drawPlan(wheel))
            assertEquals(photo,plan.fixedPrizeImageId)
            assertTrue(plan.wheel.segments.all { it.imageId==null })
            assertEquals(listOf(1,2),plan.options.map { it.ticket })
            val result=start(base,"fixed",1).complete()
            assertEquals(1,result.stock(gift).awarded)
            assertNull(result.drawPlan(wheel))
            assertEquals(SetupIssue.FIXED_PRIZE,result.setupIssue(SetupStep.PRIZES,wheel))
            assertEquals(listOf(1,2),result.saved(EventCommand.SetQuantity("g",2)).drawPlan(wheel)?.options?.map { it.ticket })
        }
        val mixed=EventOperations("e",gifts=listOf(gift),participants=people,drawRules=DrawRules(DrawMode.MIXED,excludeWinners=false))
        val person=start(mixed,"person",1).complete()
        assertEquals(1,person.stock(gift).availableForDraw)
        val pending=start(person,"prize",1)
        assertEquals(1,pending.stock(gift).reserved)
        val won=pending.complete()
        assertEquals(1,won.stock(gift).awarded)
        assertEquals("q",won.winners.last().participantId)
        assertEquals(DrawKind.MIXED_PERSON,won.drawPlan(wheel)?.kind)
        val next=start(won,"person2",0).complete()
        assertEquals(listOf("Otro","Sorpresa"),next.drawPlan(wheel)?.options?.map { it.recordLabel })
        assertEquals(1,pending.complete(RoundStatus.RECOVERED).stock(gift).availableForDraw)
        val twoSlots=wheel.copy(segments=listOf(wheel.segments.first(),wheel.segments[2]))
        assertNull(won.copy(drawRules=DrawRules()).drawPlan(twoSlots))
    }
    @Test fun oldAwardsRemainReadableWithoutDoubleCountingOrInventingIds() {
        val base=EventOperations("e",gifts=listOf(gift),participants=people)
        val old=record("old")
        val noId=record("")
        val oldRows=listOf(old,noId,noId,record("ignored",status=RoundStatus.RECOVERED),record("foreign").copy(eventId="other"))
        val migrated=base.reconcileLegacyAwards(oldRows)
        assertEquals(3,migrated.legacyAwards.size)
        assertEquals(migrated,migrated.reconcileLegacyAwards(oldRows))
        assertEquals(migrated,migrated.reconcileLegacyAwards(emptyList()))
        assertEquals(PrizeStock(1,0,0,3,2),migrated.stock(gift))
        assertEquals(2,migrated.stock(gift).shortage)
        assertFalse(migrated.canCapture("old"))
        assertNull(migrated.confirmedRound("",emptyList()))
        assertEquals(old,migrated.confirmedRound("old",emptyList()))
        assertEquals(listOf("old"),EventOverview(migrated,emptyList()).rounds.map { it.roundId })
        val assigned=migrated.saved(EventCommand.AssignWinner("old",people[0]))
        assertEquals(3,assigned.stock(gift).awarded)
        val delivered=assigned.saved(EventCommand.Deliver("old","g","p",2))
        assertEquals(PrizeStock(1,1,0,2,2),delivered.stock(gift))
        val replenished=delivered.saved(EventCommand.SetQuantity("g",4))
        assertEquals(1,replenished.stock(replenished.gifts.single()).availableForDraw)
        assertEquals(OperationResult.Rejected(OperationError.STOCK),replenished.apply(EventCommand.SetQuantity("g",2)))
        val renamed=replenished.saved(EventCommand.EditGift("g","Cesta",4))
        assertEquals(1,renamed.stock(renamed.gifts.single()).availableForDraw)
        assertEquals(listOf("Cesta","Cesta","Otro","Sorpresa"),renamed.drawPlan(wheel)?.options?.map { it.recordLabel })
        assertTrue(renamed.report("Evento").all { it.size==19 })
        assertTrue(renamed.report("Evento").any { it.first()=="RESULTADO HISTÓRICO" && it[10]=="SIN ID" })
        assertFailsWith<IllegalArgumentException> { migrated.reconcileLegacyAwards(listOf(old.copy(label="Otra"))) }
    }
    @Test fun retirementUncontrolledSlotsAndOldAwardsWithoutCatalogArePreserved() {
        val base=EventOperations("e").reconcileLegacyAwards(listOf(record("old")))
        assertEquals(4,base.drawPlan(wheel)?.options?.size)
        val catalog=base.saved(EventCommand.AddGift(gift))
        assertEquals(0,catalog.stock(gift).availableForDraw)
        val more=catalog.saved(EventCommand.SetQuantity("g",2))
        assertEquals(4,more.drawPlan(wheel)?.options?.size)
        val retired=more.saved(EventCommand.SetGiftRetired("g",true))
        assertEquals(listOf("Otro","Sorpresa"),retired.drawPlan(wheel)?.options?.map { it.recordLabel })
        val activated=retired.saved(EventCommand.SetGiftRetired("g",false))
        assertEquals(4,activated.drawPlan(wheel)?.options?.size)
        val history=EventOperations("e",gifts=listOf(gift.copy(quantity=4)),winners=listOf(WinnerRound(record("old"))))
        assertEquals(history,history.reconcileLegacyAwards(listOf(record("old"))))
        assertEquals(1,history.stock(history.gifts.single()).awarded)
        assertTrue(history.giftRenameConflicts(wheel,"g","Otro"))
        assertFalse(history.giftRenameConflicts(wheel,"g","Canasta"))
    }
}
