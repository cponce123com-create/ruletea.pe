package pe.ruletea.engine

/** A confirmed result consumes a unit even before a winner is named or receives it. */
data class PrizeStock(val total: Int,val delivered: Int,val reserved: Int,val awarded: Int,val withoutId: Int=0) {
    val committed get()=delivered+reserved+awarded
    val availableForDraw get()=(total-committed).coerceAtLeast(0)
    val availableForDelivery get()=total-delivered
    val shortage get()=(committed-total).coerceAtLeast(0)
    // Previously overbooked data remains readable; allow replenishment in steps but no reduction.
    val minimumQuantity get()=maxOf(1,minOf(total,committed))
}

/** Derived from the durable round ledger and deliveries; never persist a parallel counter. */
internal fun EventOperations.inventoryByGift(): Map<String,PrizeStock> {
    val labels=gifts.flatMap { gift -> gift.allLabels.map { it to gift.id } }.toMap()
    val deliveredIds=deliveries.mapTo(HashSet()) { it.roundId }
    val archiveIds=winners.mapTo(HashSet()) { it.round.roundId }
    val deliveredCounts=deliveries.groupingBy { it.giftId }.eachCount()
    val reserved=HashMap<String,Int>()
    val awarded=HashMap<String,Int>()
    val withoutId=HashMap<String,Int>()
    fun increment(map: MutableMap<String,Int>,id: String) { map[id]=(map[id] ?: 0)+1 }
    for(w in winners) {
        val gift=labels[w.prizeLabel] ?: continue
        if(w.round.roundId in deliveredIds) continue
        when(w.round.status) {
            RoundStatus.PENDING -> increment(reserved,gift)
            RoundStatus.REVEALED -> increment(awarded,gift)
            RoundStatus.RECOVERED -> Unit
        }
    }
    for(row in legacyAwards) {
        if(row.roundId.isNotBlank() && (row.roundId in archiveIds || row.roundId in deliveredIds)) continue
        val gift=labels[row.label] ?: continue
        increment(awarded,gift)
        if(row.roundId.isBlank()) increment(withoutId,gift)
    }
    return gifts.associate { gift ->
        gift.id to PrizeStock(gift.quantity,deliveredCounts[gift.id] ?: 0,reserved[gift.id] ?: 0,awarded[gift.id] ?: 0,withoutId[gift.id] ?: 0)
    }
}

/** Retain still-known older confirmed rows before the rolling 100-round journal can evict them.
 * No fabricated IDs: older ID-less rows are counted conservatively but cannot become deliveries.
 * Reconciliation is idempotent, including identical legacy rows without IDs.
 */
fun EventOperations.reconcileLegacyAwards(history: List<RoundRecord>): EventOperations {
    val archived=winners.mapTo(HashSet()) { it.round.roundId }
    val delivered=deliveries.mapTo(HashSet()) { it.roundId }
    val known=legacyAwards.filter { it.roundId.isNotBlank() }.associateBy { it.roundId }.toMutableMap()
    val retainedBlank=legacyAwards.filter { it.roundId.isBlank() }.groupingBy { it }.eachCount()
    val seenBlank=HashMap<RoundRecord,Int>()
    val extra=mutableListOf<RoundRecord>()
    for(row in history) {
        if(row.eventId!=eventId || row.status!=RoundStatus.REVEALED) continue
        if(row.roundId.isBlank()) {
            val count=(seenBlank[row] ?: 0)+1
            seenBlank[row]=count
            if(count>(retainedBlank[row] ?: 0)) extra.add(row)
        } else {
            val previous=known[row.roundId]
            if(previous!=null) { require(previous==row);continue }
            if(row.roundId in archived || row.roundId in delivered) continue
            known[row.roundId]=row;extra.add(row)
        }
    }
    return if(extra.isEmpty()) this else copy(legacyAwards=legacyAwards+extra)
}
