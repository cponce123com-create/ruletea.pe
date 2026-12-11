package pe.ruletea.engine

/** Read-only indexed projection for the event manager. Does not choose or mutate results. */
enum class WinnerState(val label: String) {
    PENDING("Pendiente"),RECOVERED("Recuperado"),DELIVERED("Entregado"),
    MIXED_PERSON("Participante seleccionado"),ASSIGNED("Adjudicado"),UNASSIGNED("Sin asignar")
}

enum class InventoryFilter(val label: String) {
    ALL("Todos"),AVAILABLE("Disponibles"),EXHAUSTED("Agotados"),
    OUTSTANDING("Pendientes de entrega"),SHORTAGE("Faltantes"),RETIRED("Retirados")
}
class EventOverview(private val ops: EventOperations,history: List<RoundRecord>) {
    val directory=ParticipantDirectory(ops.participants)
    val assigned=ops.winners.associateBy { it.round.roundId }
    val delivered=ops.deliveries.associateBy { it.roundId }
    private val giftCounts=ops.deliveries.groupingBy { it.giftId }.eachCount()
    private val gifts=ops.gifts.flatMap { gift -> gift.allLabels.map { it to gift } }.toMap()
    val rounds=(ops.winners.map { it.round }+ops.legacyAwards.filter { it.roundId.isNotBlank() }+history.filter { it.eventId==ops.eventId && it.roundId.isNotBlank() })
        .distinctBy { it.roundId }.sortedByDescending { it.time }
    private val roundIds=rounds.mapTo(HashSet()) { it.roundId }
    private val legacy=ops.deliveries.filter { it.roundId !in roundIds }
    // Search text is normalized once per immutable manager projection, not per keystroke.
    private data class SearchText(val label: String,val prize: String,val alias: String)
    private val searchRounds by lazy {
        rounds.associate { row -> row.roundId to SearchText(ParticipantNames.key(row.label),
            ParticipantNames.key(prize(row).orEmpty()),ParticipantNames.key(alias(participant(row)).orEmpty())) }
    }
    private val searchDeliveries by lazy {
        ops.deliveries.associate { row -> row.roundId to SearchText(ParticipantNames.key(row.resultLabel),"",
            ParticipantNames.key(alias(row.participantId).orEmpty())) }
    }
    private val searchGifts by lazy { ops.gifts.associate { gift -> gift.id to gift.allLabels.map(ParticipantNames::key) } }
    fun alias(id: String?)=directory.entry(id)?.person?.alias
    fun ticket(id: String?)=directory.entry(id)?.ticket
    fun participantDisplay(id: String?)=directory.entry(id)?.display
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
    val outstanding=rounds.filter { it.status==RoundStatus.REVEALED && it.roundId !in delivered && prize(it)!=null }
    private val outstandingIds=outstanding.mapTo(HashSet()) { it.roundId }
    val controlledOutstanding=outstanding.count { gifts[prize(it)]!=null }
    val uncontrolledOutstanding=outstanding.size-controlledOutstanding
    val unassignedOutstanding=outstanding.count { participant(it)==null }
    val missingStock=ops.gifts.sumOf { ops.stock(it).shortage }
    val historicalWithoutId=ops.legacyAwards.count { it.roundId.isBlank() }
    val needsCloseReview get()=outstanding.isNotEmpty() || historicalWithoutId>0 || missingStock>0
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
        return ticket(id)?.let { it==query.toIntOrNull() } ?: false
    }
    fun findRounds(query: String,filter: WinnerState?): List<RoundRecord> {
        val term=ParticipantNames.key(query)
        return rounds.filter { r ->
            val text=checkNotNull(searchRounds[r.roundId])
            (filter==null || state(r)==filter) &&
                (text.label.contains(term) || text.prize.contains(term) || text.alias.contains(term) ||
                    r.roundId.contains(term,true) || ticketMatches(participant(r),term))
        }
    }
    fun findLegacyDeliveries(query: String,filter: WinnerState?): List<GiftDelivery> {
        if(filter!=null && filter!=WinnerState.DELIVERED) return emptyList()
        val term=ParticipantNames.key(query)
        return legacy.filter { d ->
            val text=checkNotNull(searchDeliveries[d.roundId])
            text.label.contains(term) || text.alias.contains(term) || ticketMatches(d.participantId,term)
        }
    }
    fun findOutstanding(query: String): List<RoundRecord> =
        findRounds(query,null).filter { it.roundId in outstandingIds }

    fun findDeliveries(query: String): List<GiftDelivery> {
        val term=ParticipantNames.key(query)
        return ops.deliveries.asReversed().filter { d ->
            val text=checkNotNull(searchDeliveries[d.roundId])
            text.label.contains(term) || d.roundId.contains(term,true) || text.alias.contains(term) || ticketMatches(d.participantId,term)
        }
    }

    fun findGifts(query: String,filter: InventoryFilter): List<EventGift> {
        val term=ParticipantNames.key(query)
        return ops.gifts.filter { gift ->
            val stock=ops.stock(gift)
            checkNotNull(searchGifts[gift.id]).any { it.contains(term) } && when(filter) {
                InventoryFilter.ALL -> true
                InventoryFilter.AVAILABLE -> !gift.retired && stock.availableForDraw>0
                InventoryFilter.EXHAUSTED -> !gift.retired && stock.availableForDraw==0
                InventoryFilter.OUTSTANDING -> stock.awarded>0
                InventoryFilter.SHORTAGE -> stock.shortage>0
                InventoryFilter.RETIRED -> gift.retired
            }
        }
    }
}
