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

sealed interface EventCommand {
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
    val branding: EventBranding=EventBranding(),val closedAt: Long?=null) {
    companion object { const val GIFT_LIMIT=60;const val PARTICIPANT_LIMIT=500;const val DELIVERY_LIMIT=500 }
    init {
        require(eventId.isNotBlank() && gifts.size<=GIFT_LIMIT && participants.size<=PARTICIPANT_LIMIT && deliveries.size<=DELIVERY_LIMIT)
        require(gifts.map { it.id }.distinct().size==gifts.size && gifts.map { it.label }.distinct().size==gifts.size)
        require(participants.map { it.id }.distinct().size==participants.size)
        require(deliveries.map { it.roundId }.distinct().size==deliveries.size)
        require(deliveries.all { d -> gifts.any { it.id==d.giftId && it.label==d.resultLabel } && participants.any { it.id==d.participantId } })
        val used=deliveries.groupingBy { it.giftId }.eachCount()
        require(gifts.all { (used[it.id] ?: 0)<=it.quantity })
        require(closedAt==null || closedAt>=0)
    }
    val closed get()=closedAt!=null
    val hasData get()=gifts.isNotEmpty() || participants.isNotEmpty() || deliveries.isNotEmpty() || branding!=EventBranding() || closed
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
            is EventCommand.Deliver -> {
                if(deliveries.size>=DELIVERY_LIMIT) return reject(OperationError.LIMIT)
                if(deliveries.any { it.roundId==command.roundId }) return reject(OperationError.DUPLICATE)
                val round=history.singleOrNull { it.eventId==eventId && it.roundId==command.roundId &&
                    it.roundId.isNotBlank() && it.status==RoundStatus.REVEALED } ?: return reject(OperationError.ROUND)
                val gift=gifts.find { it.id==command.giftId } ?: return reject(OperationError.MISSING)
                if(participants.none { it.id==command.participantId }) return reject(OperationError.MISSING)
                if(gift.label!=round.label || command.time<0) return reject(OperationError.ROUND)
                if(available(gift)<=0) return reject(OperationError.STOCK)
                copy(deliveries=deliveries+GiftDelivery(round.roundId,gift.id,command.participantId,round.label,command.time))
            }
            is EventCommand.Branding -> copy(branding=command.value)
            is EventCommand.Close -> {
                if(command.time<0) return reject(OperationError.INVALID)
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
        deliveries.forEach { add(listOf("ENTREGA",title,it.giftId,it.resultLabel,"","1","",it.participantId,it.roundId,it.time.toString(),"ENTREGADO")) }
    }
}
