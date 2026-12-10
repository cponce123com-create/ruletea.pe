package pe.ruletea.engine

import kotlin.test.*

class EventOperationsTest {
    private val gift=EventGift("gift","Regalo",2)
    private val person=FreeParticipant("p1","Invitado")
    private val base=EventOperations("e",listOf(gift),listOf(person))
    private fun round(id:String,event:String="e",label:String="Regalo",status:RoundStatus=RoundStatus.REVEALED)=
        RoundRecord("Evento",label,100,event,id,status)
    private fun EventOperations.saved(command:EventCommand,history:List<RoundRecord> = emptyList()) =
        assertIs<OperationResult.Saved>(apply(command,history)).value
    private fun deliver(id:String)=EventCommand.Deliver(id,"gift","p1",200)
    @Test fun deliveryRequiresConfirmedMatchingRoundAndAvailableStock() {
        val history=listOf(round("a"),round("b"),round("c"),round("d",status=RoundStatus.RECOVERED),
            round("foreign",event="other"),round("wrong",label="Chocolate"))
        for(id in listOf("d","foreign","wrong","missing")) assertEquals(OperationResult.Rejected(OperationError.ROUND),base.apply(deliver(id),history))
        val one=base.saved(deliver("a"),history)
        assertEquals(1,one.available(gift))
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),one.apply(deliver("a"),history))
        val two=one.saved(deliver("b"),history)
        assertEquals(0,two.available(gift))
        assertEquals(OperationResult.Rejected(OperationError.STOCK),two.apply(deliver("c"),history))
        assertEquals(OperationResult.Rejected(OperationError.STOCK),two.apply(EventCommand.SetQuantity("gift",1)))
        assertEquals(OperationResult.Rejected(OperationError.MISSING),base.apply(EventCommand.Deliver("a","gift","unknown",200),history))
    }
    @Test fun limitsAndDuplicateIdsAreEnforced() {
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),base.apply(EventCommand.AddGift(gift.copy(id="other"))))
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),base.apply(EventCommand.Register(person)))
        val full=base.copy(participants=List(500){FreeParticipant("p"+it,"Alias")})
        assertEquals(OperationResult.Rejected(OperationError.LIMIT),full.apply(EventCommand.Register(FreeParticipant("new","Alias"))))
        assertFailsWith<IllegalArgumentException>{EventGift("id","",1)}
        assertFailsWith<IllegalArgumentException>{FreeParticipant("id","A\nB")}
    }
    @Test fun closedEventIsImmutableAndReportDoesNotExposeAliases() {
        val closed=base.saved(deliver("a"),listOf(round("a"))).saved(EventCommand.Close(300))
        assertTrue(closed.closed)
        assertEquals(OperationResult.Rejected(OperationError.CLOSED),closed.apply(EventCommand.SetQuantity("gift",3)))
        assertEquals(OperationResult.Rejected(OperationError.CLOSED),closed.apply(deliver("b"),listOf(round("b"))))
        assertTrue(closed.report("Evento").flatten().contains("p1"))
        assertFalse(closed.report("Evento").flatten().contains("Invitado"))
        assertEquals(1,closed.available(gift))
    }
    @Test fun brandingAndImagesAreReferencedWithoutAffectingStock() {
        val image="a".repeat(64)
        val edited=base.saved(EventCommand.SetPhoto("gift",image)).saved(EventCommand.Branding(EventBranding("Organizador","Patrocinador","Bienvenidos","b".repeat(64))))
        assertEquals(setOf(image,"b".repeat(64)),edited.referencedImages())
        assertEquals(2,edited.available(edited.gifts.first()))
        assertEquals(OperationResult.Rejected(OperationError.INVALID),edited.apply(EventCommand.SetPhoto("gift","invalid")))
    }
}
