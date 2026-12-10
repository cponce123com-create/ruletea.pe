package pe.ruletea.engine

import kotlin.test.*

class DomainBoundariesTest {
    private fun wheel(count: Int,seconds: Int=45)=WheelConfig("Evento",List(count) { Segment("Casilla ${it+1}",0xFF112233) },seconds)
    @Test fun wheelBoundariesAndAllSelections() {
        for(count in 2..60) {
            val config=wheel(count)
            for(index in config.segments.indices) {
                val item=PrepareRound(WheelSelector { index }).execute(config,"event","round",100L)
                assertEquals(index,item.selectedIndex)
                assertEquals(config.segments[index].label,item.record.label)
                assertEquals(RoundStatus.PENDING,item.record.status)
            }
            assertFailsWith<IllegalArgumentException> { PrepareRound(WheelSelector { count }).execute(config,"event","round",100L) }
        }
        assertFailsWith<IllegalArgumentException> { wheel(1) }
        assertFailsWith<IllegalArgumentException> { wheel(61) }
        assertFailsWith<IllegalArgumentException> { wheel(2,9) }
        assertFailsWith<IllegalArgumentException> { wheel(60,91) }
        assertEquals(10,wheel(2,10).durationSeconds)
        assertEquals(90,wheel(60,90).durationSeconds)
        assertFailsWith<IllegalArgumentException> { Segment("",0xFF112233) }
        assertFailsWith<IllegalArgumentException> { Segment("A",0x00112233) }
        assertFailsWith<IllegalArgumentException> { PrepareRound().execute(wheel(2),"","r",1L) }
    }
    @Test fun eventLibraryAcceptsExactlyTwentyAndRejectsInvalidIds() {
        val ids=(1..20).map { "event-"+it }
        EventLimits.requireValid(ids,ids.last())
        EventLimits.requireValid(ids.take(1),ids.first())
        assertFailsWith<IllegalArgumentException> { EventLimits.requireValid(ids+"extra",ids.first()) }
        assertFailsWith<IllegalArgumentException> { EventLimits.requireValid(emptyList(),"") }
        assertFailsWith<IllegalArgumentException> { EventLimits.requireValid(listOf("a","a"),"a") }
        assertFailsWith<IllegalArgumentException> { EventLimits.requireValid(listOf(""),"") }
        assertFailsWith<IllegalArgumentException> { EventLimits.requireValid(ids,"missing") }
    }
    @Test fun ledgerRejectsInconsistentDataButAllowsEmptyAndLegacy() {
        val entry=RoundRecord("Event","A",123,"event","id")
        assertTrue(RoundLedger(emptyList()).history.isEmpty())
        assertNull(RoundLedger(emptyList()).complete("missing"))
        assertEquals(2,RoundLedger(listOf(entry.copy(roundId=""),entry.copy(roundId=""))).history.size)
        assertFailsWith<IllegalArgumentException> { RoundLedger(listOf(entry,entry)) }
        assertFailsWith<IllegalArgumentException> { RoundLedger(listOf(entry.copy(status=RoundStatus.PENDING))) }
        assertFailsWith<IllegalArgumentException> { RoundLedger(emptyList(),entry) }
        assertFailsWith<IllegalArgumentException> { RoundLedger(listOf(entry),entry.copy(status=RoundStatus.PENDING)) }
    }
}
