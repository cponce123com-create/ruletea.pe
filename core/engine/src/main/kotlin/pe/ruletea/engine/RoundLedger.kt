package pe.ruletea.engine

enum class RoundStatus { PENDING, REVEALED, RECOVERED }

data class RoundRecord(
    val event: String,
    val label: String,
    val time: Long,
    val eventId: String="legacy",
    val roundId: String="",
    val status: RoundStatus=RoundStatus.REVEALED
)

/** The preview and commit use the same ordered, deterministic history projection. */
data class RestoreHistoryMerge(val retained: List<RoundRecord>,val discarded: List<RoundRecord>)

data class RoundLedger(val history: List<RoundRecord>,val pending: RoundRecord?=null) {
    companion object {
        const val LIMIT=100
        fun mergeForRestore(existing: List<RoundRecord>,imported: List<RoundRecord>): RestoreHistoryMerge {
            RoundLedger(existing);RoundLedger(imported)
            val sorted=(existing+imported).sortedByDescending { it.time }
            val ids=sorted.map { it.roundId }.filter { it.isNotBlank() }
            require(ids.distinct().size==ids.size)
            return RestoreHistoryMerge(sorted.take(LIMIT),sorted.drop(LIMIT))
        }
    }
    init {
        require(history.size<=LIMIT && history.none { it.status==RoundStatus.PENDING })
        val ids=history.map { it.roundId }.filter { it.isNotBlank() }
        require(ids.distinct().size==ids.size)
        require(pending==null || (pending.status==RoundStatus.PENDING && pending.roundId.isNotBlank() && pending.roundId !in ids))
    }
    fun begin(record: RoundRecord): RoundLedger? {
        if(pending!=null || record.roundId.isBlank() || history.any { it.roundId==record.roundId }) return null
        return copy(pending=record.copy(status=RoundStatus.PENDING))
    }
    fun complete(id: String): RoundLedger? {
        if(id.isBlank()) return null
        if(history.any { it.roundId==id && it.status==RoundStatus.REVEALED }) return this
        val item=pending?.takeIf { it.roundId==id } ?: return null
        return close(item,RoundStatus.REVEALED)
    }
    fun recover(): RoundLedger = pending?.let { close(it,RoundStatus.RECOVERED) } ?: this
    private fun close(item: RoundRecord,status: RoundStatus): RoundLedger =
        RoundLedger((listOf(item.copy(status=status))+history.filter { it.roundId!=item.roundId }).take(LIMIT))
}
