package pe.ruletea.engine

private fun safeText(value: String,max: Int,optional: Boolean=false): Boolean =
    value.length<=max && value==value.trim() && (optional || value.isNotBlank()) && value.none { it.isISOControl() }
private fun safeId(value: String)=value.length in 1..128 && value.none { it.isWhitespace() || it.isISOControl() }

data class EventGift(val id: String,val label: String,val quantity: Int,val imageId: String?=null) {
    init { require(safeId(id) && safeText(label,40) && quantity in 1..10000 && (imageId==null || AssetRules.validId(imageId))) }
}
data class FreeParticipant(val id: String,val alias: String) {
    init { require(safeId(id) && safeText(alias,60)) }
}
data class GiftDelivery(val roundId: String,val giftId: String,val participantId: String,val resultLabel: String,val time: Long) {
    init { require(safeId(roundId) && safeId(giftId) && safeId(participantId) && safeText(resultLabel,40) && time>=0) }
}
data class EventBranding(val organizer: String="",val sponsor: String="",val welcome: String="",val logoId: String?=null) {
    init { require(safeText(organizer,60,true) && safeText(sponsor,60,true) && safeText(welcome,100,true) && (logoId==null || AssetRules.validId(logoId))) }
}

/** Per-event result retained beyond the rolling journal. Names never enter RoundRecord. */
data class WinnerRound(val round: RoundRecord,val participantId: String?=null) {
    init {
        require(safeId(round.roundId) && round.label.isNotBlank() && round.label.length<=40 &&
            round.event.length in 1..80 && round.time>=0)
        require(participantId==null || safeId(participantId))
    }
}

sealed interface EventCommand {
    data class AssignWinner(val roundId: String,val participant: FreeParticipant): EventCommand
    data class AddGift(val gift: EventGift): EventCommand
    data class SetQuantity(val giftId: String,val quantity: Int): EventCommand
    data class SetPhoto(val giftId: String,val imageId: String?): EventCommand
    data class Register(val participant: FreeParticipant): EventCommand
    data class Deliver(val roundId: String,val giftId: String,val participantId: String,val time: Long): EventCommand
    data class Branding(val value: EventBranding): EventCommand
    data class Close(val time: Long): EventCommand
}

enum class OperationError { CLOSED, LIMIT, DUPLICATE, MISSING, INVALID, STOCK, ROUND }
sealed interface OperationResult {
    data class Saved(val value: EventOperations): OperationResult
    data class Rejected(val error: OperationError): OperationResult
}

/** Offline event administration. Never selects a round or modifies the wheel's probabilities. */
data class EventOperations(val eventId: String,val gifts: List<EventGift> = emptyList(),
    val participants: List<FreeParticipant> = emptyList(),val deliveries: List<GiftDelivery> = emptyList(),
    val branding: EventBranding=EventBranding(),val closedAt: Long?=null,val winners: List<WinnerRound> = emptyList()) {
    companion object { const val GIFT_LIMIT=60;const val PARTICIPANT_LIMIT=500;const val DELIVERY_LIMIT=500;const val WINNER_LIMIT=500 }
    init {
        require(eventId.isNotBlank() && gifts.size<=GIFT_LIMIT && participants.size<=PARTICIPANT_LIMIT && deliveries.size<=DELIVERY_LIMIT)
        require(gifts.map { it.id }.distinct().size==gifts.size && gifts.map { it.label }.distinct().size==gifts.size)
        require(participants.map { it.id }.distinct().size==participants.size)
        require(deliveries.map { it.roundId }.distinct().size==deliveries.size)
        require(deliveries.all { d -> gifts.any { it.id==d.giftId && it.label==d.resultLabel } && participants.any { it.id==d.participantId } })
        val used=deliveries.groupingBy { it.giftId }.eachCount()
        require(gifts.all { (used[it.id] ?: 0)<=it.quantity })
        require(winners.size<=WINNER_LIMIT && winners.map { it.round.roundId }.distinct().size==winners.size)
        require(winners.count { it.round.status==RoundStatus.PENDING }<=1)
        require(winners.all { w -> w.round.eventId==eventId && (w.participantId==null || participants.any { it.id==w.participantId }) })
        require(deliveries.all { d -> winners.firstOrNull { it.round.roundId==d.roundId }?.let { w ->
            w.round.status==RoundStatus.REVEALED && w.round.label==d.resultLabel && w.participantId==d.participantId
        } ?: true })
        require(closedAt==null || (closedAt>=0 && winners.none { it.round.status==RoundStatus.PENDING }))
    }
    val closed get()=closedAt!=null
    val hasData get()=gifts.isNotEmpty() || participants.isNotEmpty() || deliveries.isNotEmpty() || branding!=EventBranding() || closed || winners.isNotEmpty()
    fun canCapture(id: String)=!closed && winners.size<WINNER_LIMIT && winners.none { it.round.roundId==id || it.round.status==RoundStatus.PENDING } && deliveries.none { it.roundId==id }

    /** Repository calls this before motion, in the same transaction as the pending journal. */
    fun startWinner(round: RoundRecord,person: FreeParticipant?): EventOperations {
        require(canCapture(round.roundId) && round.eventId==eventId && round.status==RoundStatus.PENDING)
        val existing=person?.let { p -> participants.firstOrNull { it.id==p.id } }
        require(existing==null || existing==person)
        val people=if(person!=null && existing==null) participants+person else participants
        return copy(participants=people,winners=winners+WinnerRound(round,person?.id))
    }

    /** Terminal transition is atomic with the journal, including legacy pending recovery. */
    fun capture(round: RoundRecord): EventOperations {
        require(round.status!=RoundStatus.PENDING && round.eventId==eventId)
        val previous=winners.firstOrNull { it.round.roundId==round.roundId }
        if(previous!=null) {
            if(previous.round==round) return this
            require(previous.round.status==RoundStatus.PENDING && previous.round.copy(status=round.status)==round)
            return copy(winners=winners.map { if(it==previous) it.copy(round=round) else it })
        }
        require(canCapture(round.roundId))
        return copy(winners=winners+WinnerRound(round))
    }

    fun confirmedRound(id: String,history: List<RoundRecord>): RoundRecord? =
        (winners.firstOrNull { it.round.roundId==id }?.round
            ?: history.singleOrNull { it.eventId==eventId && it.roundId==id })
            ?.takeIf { it.roundId.isNotBlank() && it.status==RoundStatus.REVEALED }

    fun delivered(giftId: String)=deliveries.count { it.giftId==giftId }
    fun available(gift: EventGift)=gift.quantity-delivered(gift.id)
    fun referencedImages()=(gifts.mapNotNull { it.imageId }+listOfNotNull(branding.logoId)).toSet()
    fun apply(command: EventCommand,history: List<RoundRecord> = emptyList()): OperationResult {
        fun reject(error: OperationError)=OperationResult.Rejected(error)
        if(closed) return reject(OperationError.CLOSED)
        val next=when(command) {
            is EventCommand.AddGift -> {
                if(gifts.size>=GIFT_LIMIT) return reject(OperationError.LIMIT)
                if(gifts.any { it.id==command.gift.id || it.label==command.gift.label }) return reject(OperationError.DUPLICATE)
                copy(gifts=gifts+command.gift)
            }
            is EventCommand.SetQuantity -> {
                val gift=gifts.find { it.id==command.giftId } ?: return reject(OperationError.MISSING)
                if(command.quantity !in 1..10000 || command.quantity<delivered(gift.id)) return reject(OperationError.STOCK)
                copy(gifts=gifts.map { if(it.id==gift.id) it.copy(quantity=command.quantity) else it })
            }
            is EventCommand.SetPhoto -> {
                if(gifts.none { it.id==command.giftId }) return reject(OperationError.MISSING)
                if(command.imageId!=null && !AssetRules.validId(command.imageId)) return reject(OperationError.INVALID)
                copy(gifts=gifts.map { if(it.id==command.giftId) it.copy(imageId=command.imageId) else it })
            }
            is EventCommand.Register -> {
                if(participants.size>=PARTICIPANT_LIMIT) return reject(OperationError.LIMIT)
                if(participants.any { it.id==command.participant.id }) return reject(OperationError.DUPLICATE)
                copy(participants=participants+command.participant)
            }
            is EventCommand.AssignWinner -> {
                if(deliveries.any { it.roundId==command.roundId }) return reject(OperationError.DUPLICATE)
                val round=confirmedRound(command.roundId,history) ?: return reject(OperationError.ROUND)
                val previous=winners.firstOrNull { it.round.roundId==command.roundId }
                if(previous?.participantId!=null) {
                    return if(previous.participantId==command.participant.id &&
                        participants.any { it==command.participant }) OperationResult.Saved(this)
                        else reject(OperationError.DUPLICATE)
                }
                if(previous==null && winners.size>=WINNER_LIMIT) return reject(OperationError.LIMIT)
                val existing=participants.firstOrNull { it.id==command.participant.id }
                if(existing!=null && existing!=command.participant) return reject(OperationError.DUPLICATE)
                if(existing==null && participants.size>=PARTICIPANT_LIMIT) return reject(OperationError.LIMIT)
                val assigned=WinnerRound(round,command.participant.id)
                copy(participants=if(existing==null) participants+command.participant else participants,
                    winners=if(previous==null) winners+assigned else winners.map { if(it==previous) assigned else it })
            }
            is EventCommand.Deliver -> {
                if(deliveries.size>=DELIVERY_LIMIT) return reject(OperationError.LIMIT)
                if(deliveries.any { it.roundId==command.roundId }) return reject(OperationError.DUPLICATE)
                val round=confirmedRound(command.roundId,history) ?: return reject(OperationError.ROUND)
                val previous=winners.firstOrNull { it.round.roundId==command.roundId }
                if(previous?.participantId!=null && previous.participantId!=command.participantId) return reject(OperationError.DUPLICATE)
                val gift=gifts.find { it.id==command.giftId } ?: return reject(OperationError.MISSING)
                if(participants.none { it.id==command.participantId }) return reject(OperationError.MISSING)
                if(gift.label!=round.label || command.time<0) return reject(OperationError.ROUND)
                if(available(gift)<=0) return reject(OperationError.STOCK)
                copy(deliveries=deliveries+GiftDelivery(round.roundId,gift.id,command.participantId,round.label,command.time),
                    winners=winners.map { if(it.round.roundId==round.roundId) it.copy(participantId=command.participantId) else it })
            }
            is EventCommand.Branding -> copy(branding=command.value)
            is EventCommand.Close -> {
                if(command.time<0) return reject(OperationError.INVALID)
                if(winners.any { it.round.status==RoundStatus.PENDING }) return reject(OperationError.ROUND)
                copy(closedAt=command.time)
            }
        }
        return OperationResult.Saved(next)
    }
    /** Codes only: participant aliases are not included in the exported report. */
    fun report(title: String): List<List<String>> = buildList {
        add(listOf("Tipo","Evento","ID","Etiqueta","Cantidad total","Entregadas","Disponibles","ID participante","ID ronda","Fecha UTC ms","Estado"))
        add(listOf("EVENTO",title,eventId,"","","","","","",closedAt?.toString() ?: "",if(closed) "CERRADO" else "ABIERTO"))
        gifts.forEach { add(listOf("OBSEQUIO",title,it.id,it.label,it.quantity.toString(),delivered(it.id).toString(),available(it).toString(),"","","","")) }
        participants.forEach { add(listOf("PARTICIPANTE",title,it.id,"","","","","","","","REGISTRADO")) }
        winners.forEach { w ->
            val state=when {
                w.round.status==RoundStatus.PENDING -> "PENDIENTE"
                w.round.status==RoundStatus.RECOVERED -> "RECUPERADO"
                deliveries.any { it.roundId==w.round.roundId } -> "ENTREGADO"
                w.participantId!=null -> "ADJUDICADO"
                else -> "SIN ASIGNAR"
            }
            add(listOf("RESULTADO",title,"",w.round.label,"","","",w.participantId.orEmpty(),w.round.roundId,w.round.time.toString(),state))
        }
        deliveries.forEach { add(listOf("ENTREGA",title,it.giftId,it.resultLabel,"","1","",it.participantId,it.roundId,it.time.toString(),"ENTREGADO")) }
    }
}
