package pe.ruletea.engine

import kotlin.test.*

class ParticipantAdministrationTest {
    @Test fun directoryAndBatchAgreeOnHomonymsAndPermanentTickets() {
        val people=listOf(FreeParticipant("a","José  Luis",true),FreeParticipant("b","Ana"),
            FreeParticipant("c","JOSE\u0301 LUIS"),FreeParticipant("d","Luis"))
        val directory=ParticipantDirectory(people)
        assertEquals(listOf(1,3),directory.duplicates("  JOSÉ Luis ").map { it.ticket })
        assertEquals(listOf(1),directory.duplicates("José Luis","c").map { it.ticket })
        assertEquals(listOf(3),directory.find("jose\u0301 luis",includeRetired=false).map { it.ticket })
        assertEquals(listOf(1),directory.find("01").map { it.ticket })
        assertTrue(directory.find("01",includeRetired=false).isEmpty())
        assertEquals("02 · Ana",directory.entry("b")?.display)
        assertEquals("01 · José  Luis (retirado)",directory.entry("a")?.display)
        assertEquals(listOf(3),directory.find("",onlyId="c").map { it.ticket })
        assertTrue(directory.find("05").isEmpty())
        assertTrue(directory.duplicates("Nuevo").isEmpty())
        assertNull(directory.entry("missing"))
        val preview=ParticipantBatch.preview("JOSÉ Luis\nCarmen\n CARMEN ",people)
        assertEquals(2,preview.duplicates)
        assertFalse(preview.canRegister(false))
        assertTrue(preview.canRegister(true))
        assertEquals(500,ParticipantDirectory(List(500){ FreeParticipant("p"+it,"Persona "+it) }).find("500").single().ticket)
    }
    @Test fun deliverySummarySeparatesControlledUncontrolledAndHistoricalObligations() {
        fun row(id: String,label: String,status: RoundStatus=RoundStatus.REVEALED)=RoundRecord("Evento",label,1,"e",id,status)
        val gift=EventGift("g","Canasta",1,previousLabels=setOf("Cesta"))
        val extra=EventGift("b","Otro",3)
        val retired=EventGift("c","Retirado",1,retired=true)
        val p=FreeParticipant("p","Ana")
        val q=FreeParticipant("q","Luis",true)
        val a=row("a","Cesta")
        val b=row("b","Canasta")
        val delivered=row("d","Otro")
        val uncontrolled=row("u","Sorpresa")
        val recovered=row("rec","Canasta",RoundStatus.RECOVERED)
        val old=row("","Canasta")
        val value=EventOperations("e",gifts=listOf(gift,extra,retired),participants=listOf(p,q),
            winners=listOf(WinnerRound(a,p.id),WinnerRound(b),WinnerRound(delivered,q.id),WinnerRound(uncontrolled),WinnerRound(recovered)),
            deliveries=listOf(GiftDelivery("d","b",q.id,"Otro",2)),legacyAwards=listOf(old))
        val view=EventOverview(value,emptyList())
        assertEquals(2,view.controlledOutstanding)
        assertEquals(1,view.uncontrolledOutstanding)
        assertEquals(2,view.unassignedOutstanding)
        assertEquals(2,view.missingStock)
        assertEquals(1,view.historicalWithoutId)
        assertTrue(view.needsCloseReview)
        assertEquals(setOf("a","b","u"),view.outstanding.map { it.roundId }.toSet())
        assertEquals(listOf("a"),view.findOutstanding("01").map { it.roundId })
        assertEquals(listOf("d"),view.findDeliveries("02").map { it.roundId })
        assertEquals(listOf("d"),view.findDeliveries("luis").map { it.roundId })
        assertTrue(view.findDeliveries("no existe").isEmpty())
        assertEquals(listOf("g"),view.findGifts("cesta",InventoryFilter.EXHAUSTED).map { it.id })
        assertEquals(listOf("g"),view.findGifts("",InventoryFilter.SHORTAGE).map { it.id })
        assertEquals(listOf("g"),view.findGifts("",InventoryFilter.OUTSTANDING).map { it.id })
        assertEquals(listOf("b"),view.findGifts("",InventoryFilter.AVAILABLE).map { it.id })
        assertEquals(listOf("c"),view.findGifts("",InventoryFilter.RETIRED).map { it.id })
        assertEquals(3,view.findGifts("",InventoryFilter.ALL).size)
        assertFalse(EventOverview(EventOperations("e"),emptyList()).needsCloseReview)
    }
}
