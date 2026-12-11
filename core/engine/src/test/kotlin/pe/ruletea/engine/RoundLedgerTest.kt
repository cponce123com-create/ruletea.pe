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
    @Test fun restorationSortsBothHistoriesAndKeepsNewestWithStableTies() {
        val existing=(1..100).map { record("local-"+it).copy(time=it.toLong()) }
        val imported=listOf(record("new").copy(time=101),record("old").copy(time=0),record("tie").copy(time=100))
        val plan=RoundLedger.mergeForRestore(existing,imported)
        assertEquals(100,plan.retained.size)
        assertEquals(listOf("new","local-100","tie"),plan.retained.take(3).map { it.roundId })
        assertEquals(listOf("local-2","local-1","old"),plan.discarded.map { it.roundId })
        assertEquals(existing,existing.toList())
        assertFailsWith<IllegalArgumentException> { RoundLedger.mergeForRestore(existing,listOf(existing.first())) }
        assertEquals(emptyList(),RoundLedger.mergeForRestore(emptyList(),emptyList()).discarded)
    }
}
