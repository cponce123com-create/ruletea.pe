package pe.ruletea.engine

/** Read-only indexed projection for the event manager. Does not choose or mutate results. */
enum class WinnerState(val label: String) {
    PENDING("Pendiente"),RECOVERED("Recuperado"),DELIVERED("Entregado"),
    MIXED_PERSON("Participante seleccionado"),ASSIGNED("Adjudicado"),UNASSIGNED("Sin asignar")
}

class EventOverview(private val ops: EventOperations,history: List<RoundRecord>) {
    private val people=ops.participants.associateBy { it.id }
    private val tickets=ops.participants.mapIndexed { i,p -> p.id to i+1 }.toMap()
    val assigned=ops.winners.associateBy { it.round.roundId }
    val delivered=ops.deliveries.associateBy { it.roundId }
    private val giftCounts=ops.deliveries.groupingBy { it.giftId }.eachCount()
    private val gifts=ops.gifts.flatMap { gift -> gift.allLabels.map { it to gift } }.toMap()
    val rounds=(ops.winners.map { it.round }+ops.legacyAwards.filter { it.roundId.isNotBlank() }+history.filter { it.eventId==ops.eventId && it.roundId.isNotBlank() })
        .distinctBy { it.roundId }.sortedByDescending { it.time }
    private val roundIds=rounds.mapTo(HashSet()) { it.roundId }
    private val legacy=ops.deliveries.filter { it.roundId !in roundIds }
    fun alias(id: String?)=people[id]?.alias
    fun participant(r: RoundRecord)=assigned[r.roundId]?.participantId ?: delivered[r.roundId]?.participantId
    fun prize(r: RoundRecord): String? {
        val winner=assigned[r.roundId]
        return if(winner==null) r.label else winner.prizeLabel
    }
    fun availableGift(r: RoundRecord): EventGift? =
        gifts[prize(r)]?.takeIf { it.quantity>(giftCounts[it.id] ?: 0) }
    val candidates=rounds.filter { r -> r.eventId==ops.eventId && r.status==RoundStatus.REVEALED &&
        r.roundId.isNotBlank() && r.roundId !in delivered && availableGift(r)!=null }
    val candidateIds=candidates.mapTo(HashSet()) { it.roundId }
    fun state(r: RoundRecord): WinnerState=when {
        r.status==RoundStatus.PENDING -> WinnerState.PENDING
        r.status==RoundStatus.RECOVERED -> WinnerState.RECOVERED
        r.roundId in delivered -> WinnerState.DELIVERED
        assigned[r.roundId]?.kind==DrawKind.MIXED_PERSON -> WinnerState.MIXED_PERSON
        assigned[r.roundId]?.participantId!=null -> WinnerState.ASSIGNED
        else -> WinnerState.UNASSIGNED
    }
    private fun ticketMatches(id: String?,query: String): Boolean {
        if(query.isEmpty() || query.any { !it.isDigit() }) return false
        return tickets[id]?.let { it==query.toIntOrNull() } ?: false
    }
    fun findRounds(query: String,filter: WinnerState?): List<RoundRecord> {
        val term=query.trim()
        return rounds.filter { r ->
            (filter==null || state(r)==filter) &&
                (r.label.contains(term,true) || prize(r).orEmpty().contains(term,true) ||
                    alias(participant(r)).orEmpty().contains(term,true) || r.roundId.contains(term,true) ||
                    ticketMatches(participant(r),term))
        }
    }
    fun findLegacyDeliveries(query: String,filter: WinnerState?): List<GiftDelivery> {
        if(filter!=null && filter!=WinnerState.DELIVERED) return emptyList()
        val term=query.trim()
        return legacy.filter { d -> d.resultLabel.contains(term,true) || alias(d.participantId).orEmpty().contains(term,true) ||
            ticketMatches(d.participantId,term) }
    }
}
