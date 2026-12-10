package pe.ruletea.engine

import kotlin.test.*

class RoundLedgerTest {
    private fun record(id: String)=RoundRecord("Evento","Regalo",123L,"event-1",id)
    @Test fun oneOpenRoundAndOneResult() {
        val start=RoundLedger(emptyList()).begin(record("a"))!!
        assertEquals(RoundStatus.PENDING,start.pending?.status)
        assertNull(start.begin(record("b")))
        assertNull(start.complete("b"))
        val end=start.complete("a")!!
        assertNull(end.pending)
        assertEquals(RoundStatus.REVEALED,end.history.single().status)
        assertEquals(end,end.complete("a"))
        assertNull(end.begin(record("a")))
    }
    @Test fun interruptionPreservesOriginalSelection() {
        val start=RoundLedger(emptyList()).begin(record("a"))!!
        val recovered=start.recover()
        assertEquals(record("a").copy(status=RoundStatus.RECOVERED),recovered.history.single())
        assertNull(recovered.pending)
        assertEquals(recovered,recovered.recover())
        assertNull(recovered.complete("a"))
    }
    @Test fun capsHistoryAndPreservesLegacyRecords() {
        val history=(1..100).map { record(it.toString()) }
        val result=RoundLedger(history).begin(record("new"))!!.complete("new")!!
        assertEquals(100,result.history.size)
        assertEquals("new",result.history.first().roundId)
        assertEquals("99",result.history.last().roundId)
        val legacy=RoundRecord("Antiguo","Estrella",10L)
        assertTrue(RoundLedger(listOf(legacy)).begin(record("new"))!!.recover().history.contains(legacy))
        assertNull(RoundLedger(emptyList()).begin(record("")))
    }
}
