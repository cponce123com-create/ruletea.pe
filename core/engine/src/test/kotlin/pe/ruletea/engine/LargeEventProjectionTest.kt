package pe.ruletea.engine

import kotlin.test.*

class LargeEventProjectionTest {
    @Test fun maximumRosterInventoryAndArchiveSearchRemainEquivalentToDirectScans() {
        val people=List(500) { FreeParticipant("p"+it,"Persona "+it,it%17==0) }
        val gifts=List(60) { EventGift("g"+it,"Premio "+it,100,previousLabels=setOf("Antiguo "+it)) }
        val rows=List(500) { i -> RoundRecord("Evento",if(i%2==0) "Premio "+i%60 else "Antiguo "+i%60,i.toLong(),"e","round-"+i) }
        val winners=rows.mapIndexed { i,row -> WinnerRound(row,people[i].id) }
        val deliveries=rows.take(250).mapIndexed { i,row -> GiftDelivery(row.roundId,gifts[i%60].id,people[i].id,row.label,row.time) }
        val ops=EventOperations("e",gifts,people,deliveries,winners=winners)
        val overview=EventOverview(ops,rows.takeLast(100))
        assertEquals(500,overview.rounds.size)
        assertEquals(250,overview.outstanding.size)
        assertEquals(people.map { it.id }.toSet(),ops.confirmedWinnerIds())
        for(gift in gifts) {
            assertEquals(gift,ops.giftForLabel(gift.label))
            assertEquals(gift,ops.giftForLabel(gift.previousLabels.single()))
            assertEquals(deliveries.count { it.giftId==gift.id },ops.delivered(gift.id))
            val stock=ops.stock(gift)
            assertEquals(rows.count { gift.matches(it.label) },stock.committed)
            assertEquals(100-stock.committed,stock.availableForDraw)
        }
        assertNull(ops.giftForLabel(null))
        assertNull(ops.giftForLabel("no existe"))
        val terms=listOf("Persona 49","  PERSONA 2 ","Antiguo 5","Premio 1","", "round-499","999")
        repeat(20) {
            for(query in terms) {
                val term=ParticipantNames.key(query)
                val expected=rows.asReversed().filterIndexed { _,row ->
                    val index=rows.indexOf(row)
                    ParticipantNames.key(row.label).contains(term) ||
                        ParticipantNames.key(people[index].alias).contains(term) || row.roundId.contains(term,true) ||
                        term.toIntOrNull()==index+1
                }
                assertEquals(expected,overview.findRounds(query,null))
            }
        }
        val renamed=ops.copy(gifts=gifts.mapIndexed { i,g -> if(i==0) g.copy(label="Nombre nuevo",previousLabels=g.allLabels) else g })
        assertNull(ops.giftForLabel("Nombre nuevo"))
        assertEquals("Nombre nuevo",renamed.resolvedPrizeLabel("Antiguo 0"))
        assertEquals(ops.stock(gifts.first()),renamed.stock(renamed.gifts.first()))
        val wheel=WheelConfig("Evento",gifts.map { Segment(it.label,0xFF123456) },10)
        assertEquals(60,ops.prizeSegments(wheel).size)
        val retired=ops.copy(gifts=gifts.mapIndexed { i,g -> if(i==0) g.copy(retired=true) else g })
        assertEquals(59,retired.prizeSegments(wheel).size)
        assertEquals(60,ops.prizeSegments(wheel).size)
    }
}
