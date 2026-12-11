package pe.ruletea.engine

import kotlin.test.*

class WinnerArchiveIntegrityTest {
    private val person=FreeParticipant("p","Persona privada")
    private val gift=EventGift("g","Regalo",250)
    private fun round(id:String,label:String)=RoundRecord("Evento",label,1,"e",id,RoundStatus.REVEALED)
    private fun pair(index:Int)=listOf(
        WinnerRound(round("person-$index","Participante 01"),person.id,DrawKind.MIXED_PERSON,1),
        WinnerRound(round("prize-$index","Regalo"),person.id,DrawKind.MIXED_PRIZE,1,linkedRoundId="person-$index")
    )

    @Test fun maximumArchiveRetainsAllResultsAndDeliveryCounts() {
        val archive=(0 until 250).flatMap(::pair)
        val deliveries=(0 until 250).map { GiftDelivery("prize-$it",gift.id,person.id,gift.label,2) }
        val event=EventOperations("e",gifts=listOf(gift),participants=listOf(person),deliveries=deliveries,
            winners=archive,drawRules=DrawRules(DrawMode.MIXED))
        assertEquals(500,event.winners.size)
        assertNull(event.awaitingMixedPrize())
        assertFalse(event.canCapture("extra"))
        assertEquals(0,event.available(gift))
        val report=event.report("Evento")
        assertEquals(500,report.count { it.first()=="RESULTADO" })
        assertEquals(250,report.count { it.first()=="ENTREGA" })
        assertEquals(250,report.count { it.first()=="RESULTADO" && it[10]=="ENTREGADO" })
        assertTrue(report.all { it.size==19 })
        assertEquals(listOf("0","0","0","0","0"),report.single { it.first()=="OBSEQUIO" }.takeLast(5))
        assertFalse(report.flatten().contains(person.alias))
    }

    @Test fun invalidLinkedRoundOrDeliveryCannotBeRestored() {
        val archive=pair(0)
        val event=EventOperations("e",gifts=listOf(gift),participants=listOf(person),winners=archive,
            drawRules=DrawRules(DrawMode.MIXED))
        assertFailsWith<IllegalArgumentException> {
            event.copy(winners=listOf(archive.last().copy(linkedRoundId="missing")))
        }
        assertFailsWith<IllegalArgumentException> {
            event.copy(winners=archive+archive.last().copy(round=round("duplicate-link","Regalo")))
        }
        assertFailsWith<IllegalArgumentException> {
            event.copy(deliveries=listOf(GiftDelivery("person-0",gift.id,person.id,gift.label,2)))
        }
    }
}
