package pe.ruletea.engine

private fun safeText(value: String,max: Int,optional: Boolean=false): Boolean =
    value.length<=max && value==value.trim() && (optional || value.isNotBlank()) && value.none { it.isISOControl() }
private fun safeId(value: String)=value.length in 1..128 && value.none { it.isWhitespace() || it.isISOControl() }

data class EventGift(val id: String,val label: String,val quantity: Int,val imageId: String?=null,
    val retired: Boolean=false,val previousLabels: Set<String> = emptySet()) {
    init {
        require(safeId(id) && safeText(label,40) && quantity in 1..10000 && (imageId==null || AssetRules.validId(imageId)))
        require(previousLabels.size<=60 && label !in previousLabels && previousLabels.all { safeText(it,40) })
    }
    fun matches(value: String?)=value!=null && (label==value || value in previousLabels)
    val allLabels get()=previousLabels+label
}
data class FreeParticipant(val id: String,val alias: String,val retired: Boolean=false) {
    init { require(safeId(id) && safeText(alias,60)) }
}
data class GiftDelivery(val roundId: String,val giftId: String,val participantId: String,val resultLabel: String,val time: Long) {
    init { require(safeId(roundId) && safeId(giftId) && safeId(participantId) && safeText(resultLabel,40) && time>=0) }
}
data class EventBranding(val organizer: String="",val sponsor: String="",val welcome: String="",val logoId: String?=null) {
    init { require(safeText(organizer,60,true) && safeText(sponsor,60,true) && safeText(welcome,100,true) && (logoId==null || AssetRules.validId(logoId))) }
}

/** Per-event result retained beyond the rolling journal. Names never enter RoundRecord. */
data class WinnerRound(val round: RoundRecord,val participantId: String?=null,
    val kind: DrawKind=DrawKind.PRIZE,val ticket: Int?=null,val fixedPrize: String?=null,val linkedRoundId: String?=null) {
    init {
        require(safeId(round.roundId) && round.label.isNotBlank() && round.label.length<=40 &&
            round.event.length in 1..80 && round.time>=0)
        require(participantId==null || safeId(participantId))
        require(if(kind==DrawKind.PRIZE) ticket==null && fixedPrize==null && linkedRoundId==null else participantId!=null && ticket!=null && ticket in 1..EventOperations.PARTICIPANT_LIMIT)
        require((kind==DrawKind.PARTICIPANT || kind==DrawKind.NUMBER)==(fixedPrize!=null))
        require(fixedPrize==null || safeText(fixedPrize,40))
        require((kind==DrawKind.MIXED_PRIZE)==(linkedRoundId!=null))
        require(linkedRoundId==null || safeId(linkedRoundId))
    }
    val prizeLabel: String? get()=when(kind) {
        DrawKind.PRIZE,DrawKind.MIXED_PRIZE -> round.label
        DrawKind.PARTICIPANT,DrawKind.NUMBER -> fixedPrize
        DrawKind.MIXED_PERSON -> null
    }
}

sealed interface EventCommand {
    data class SetDrawRules(val rules: DrawRules): EventCommand
    data class AssignWinner(val roundId: String,val participant: FreeParticipant): EventCommand
    data class AddGift(val gift: EventGift): EventCommand
    data class SetQuantity(val giftId: String,val quantity: Int): EventCommand
    data class SetPhoto(val giftId: String,val imageId: String?): EventCommand
    data class Register(val participant: FreeParticipant): EventCommand
    data class RegisterBatch(val participants: List<FreeParticipant>): EventCommand
    data class EditParticipant(val participantId: String,val alias: String): EventCommand
    data class SetParticipantRetired(val participantId: String,val retired: Boolean): EventCommand
    data class EditGift(val giftId: String,val label: String,val quantity: Int): EventCommand
    data class SetGiftRetired(val giftId: String,val retired: Boolean): EventCommand
    data class Deliver(val roundId: String,val giftId: String,val participantId: String,val time: Long): EventCommand
    data class Branding(val value: EventBranding): EventCommand
    data class Close(val time: Long): EventCommand
}

enum class OperationError { CLOSED, LIMIT, DUPLICATE, MISSING, INVALID, STOCK, ROUND }
sealed interface OperationResult {
    data class Saved(val value: EventOperations): OperationResult
    data class Rejected(val error: OperationError): OperationResult
}

/** Offline event administration. Inventory restricts eligible slots; selection stays uniform within the plan. */
data class EventOperations(val eventId: String,val gifts: List<EventGift> = emptyList(),
    val participants: List<FreeParticipant> = emptyList(),val deliveries: List<GiftDelivery> = emptyList(),
    val branding: EventBranding=EventBranding(),val closedAt: Long?=null,val winners: List<WinnerRound> = emptyList(),val drawRules: DrawRules=DrawRules(),
    val legacyAwards: List<RoundRecord> = emptyList()) {
    companion object { const val GIFT_LIMIT=60;const val PARTICIPANT_LIMIT=500;const val DELIVERY_LIMIT=500;const val WINNER_LIMIT=500 }
    init {
        require(eventId.isNotBlank() && gifts.size<=GIFT_LIMIT && participants.size<=PARTICIPANT_LIMIT && deliveries.size<=DELIVERY_LIMIT)
        val giftsById=gifts.associateBy { it.id }
        val participantIds=participants.mapTo(HashSet()) { it.id }
        val labels=gifts.flatMap { it.allLabels }
        require(giftsById.size==gifts.size && labels.distinct().size==labels.size)
        require(participantIds.size==participants.size)
        require(deliveries.map { it.roundId }.distinct().size==deliveries.size)
        require(deliveries.all { d -> giftsById[d.giftId]?.matches(d.resultLabel)==true && d.participantId in participantIds })
        val used=deliveries.groupingBy { it.giftId }.eachCount()
        require(gifts.all { (used[it.id] ?: 0)<=it.quantity })
        require(winners.size<=WINNER_LIMIT)
        val winnersById=winners.associateBy { it.round.roundId }
        require(winnersById.size==winners.size)
        require(winners.count { it.round.status==RoundStatus.PENDING }<=1)
        require(winners.all { w -> w.round.eventId==eventId && (w.participantId==null || w.participantId in participantIds) })
        val linked=winners.filter { it.kind==DrawKind.MIXED_PRIZE }
        val linkedIds=linked.mapTo(HashSet()) { it.linkedRoundId }
        require(linkedIds.size==linked.size)
        require(linked.all { w ->
            val parent=winnersById[w.linkedRoundId]
            parent!=null && parent.kind==DrawKind.MIXED_PERSON &&
                parent.round.status==RoundStatus.REVEALED && parent.participantId==w.participantId && parent.ticket==w.ticket
        })
        require(deliveries.all { d -> winnersById[d.roundId]?.let { w ->
            w.round.status==RoundStatus.REVEALED && w.prizeLabel==d.resultLabel && w.participantId==d.participantId
        } ?: true })
        require(winners.filter { it.kind!=DrawKind.PRIZE }.all { w -> participants.getOrNull(checkNotNull(w.ticket)-1)?.id==w.participantId })
        val awaiting=winners.filter { w -> w.kind==DrawKind.MIXED_PERSON && w.round.status==RoundStatus.REVEALED &&
            w.round.roundId !in linkedIds }
        require(awaiting.size<=1 && (awaiting.isEmpty() || drawRules.mode==DrawMode.MIXED))
        require(legacyAwards.size<=RoundLedger.LIMIT)
        val legacyIds=legacyAwards.map { it.roundId }.filter { it.isNotBlank() }
        require(legacyIds.distinct().size==legacyIds.size)
        require(legacyAwards.all { row -> row.eventId==eventId && row.status==RoundStatus.REVEALED &&
            row.event.length in 1..80 && row.label.isNotBlank() && row.label.length<=40 && row.time>=0 &&
            (row.roundId.isEmpty() || safeId(row.roundId)) &&
            (winnersById[row.roundId]?.round?.let { it==row } ?: true) })
        val legacyById=legacyAwards.filter { it.roundId.isNotBlank() }.associateBy { it.roundId }
        require(deliveries.all { d -> legacyById[d.roundId]?.let { it.label==d.resultLabel } ?: true })
        require(closedAt==null || (closedAt>=0 && winners.none { it.round.status==RoundStatus.PENDING } && awaiting.isEmpty()))
    }
    private val stockByGift by lazy { inventoryByGift() }
    private val giftsByLabel by lazy { gifts.flatMap { gift -> gift.allLabels.map { it to gift } }.toMap() }
    private val winnersById by lazy { winners.associateBy { it.round.roundId } }
    private val legacyById by lazy { legacyAwards.filter { it.roundId.isNotBlank() }.associateBy { it.roundId } }
    private val deliveredCounts by lazy { deliveries.groupingBy { it.giftId }.eachCount() }
    private val confirmedIds by lazy { java.util.Collections.unmodifiableSet((winners.asSequence().filter { it.round.status==RoundStatus.REVEALED && it.prizeLabel!=null }.mapNotNull { it.participantId }+deliveries.asSequence().map { it.participantId }).toSet()) }
    fun stock(gift: EventGift): PrizeStock = checkNotNull(stockByGift[gift.id])
    val closed get()=closedAt!=null
    val hasData get()=gifts.isNotEmpty() || participants.isNotEmpty() || deliveries.isNotEmpty() || branding!=EventBranding() || closed || winners.isNotEmpty() || drawRules!=DrawRules() || legacyAwards.isNotEmpty()
    fun canCapture(id: String)=!closed && winners.size<WINNER_LIMIT && winners.none { it.round.roundId==id || it.round.status==RoundStatus.PENDING } && deliveries.none { it.roundId==id } && legacyAwards.none { it.roundId==id }

    fun awaitingMixedPrize(): WinnerRound? {
        val linked=winners.asSequence().filter { it.kind==DrawKind.MIXED_PRIZE }.map { it.linkedRoundId }.toHashSet()
        return winners.lastOrNull { w ->
            w.kind==DrawKind.MIXED_PERSON && w.round.status==RoundStatus.REVEALED && w.round.roundId !in linked
        }
    }

    /** The roster is append-only; the stored index is the permanent ticket. */
    /** Mixed selection alone is not a prize; an interrupted prize does not exclude the person. */
    fun confirmedWinnerIds(): Set<String> = confirmedIds

    fun eligibleParticipants(rules: DrawRules=drawRules): List<IndexedValue<FreeParticipant>> {
        val excluded=if(rules.excludeWinners && rules.mode!=DrawMode.PRIZES) confirmedWinnerIds() else emptySet()
        return participants.withIndex().filter { !it.value.retired && it.value.id !in excluded }
    }

    fun giftForLabel(label: String?): EventGift? = giftsByLabel[label]
    fun resolvedPrizeLabel(label: String): String=giftForLabel(label)?.label ?: label
    fun isPrizeActive(label: String): Boolean=giftForLabel(label)?.retired!=true
    fun isPrizeDrawable(label: String): Boolean=giftForLabel(label)?.let { !it.retired && stock(it).availableForDraw>0 } ?: true

    /** Repository calls this before motion, in the same transaction as the pending journal. */
    fun startWinner(round: RoundRecord,person: FreeParticipant?,selection: DrawSelection?=null): EventOperations {
        require(canCapture(round.roundId) && round.eventId==eventId && round.status==RoundStatus.PENDING)
        require(if(selection==null) drawRules.mode==DrawMode.PRIZES else when(selection.kind) {
            DrawKind.PRIZE -> false
            DrawKind.PARTICIPANT -> drawRules.mode==DrawMode.PARTICIPANTS && selection.fixedPrize==drawRules.fixedPrize?.let(::resolvedPrizeLabel)
            DrawKind.NUMBER -> drawRules.mode==DrawMode.NUMBERS && selection.fixedPrize==drawRules.fixedPrize?.let(::resolvedPrizeLabel)
            DrawKind.MIXED_PERSON -> drawRules.mode==DrawMode.MIXED && awaitingMixedPrize()==null && winners.size<=WINNER_LIMIT-2
            DrawKind.MIXED_PRIZE -> drawRules.mode==DrawMode.MIXED && awaitingMixedPrize()?.round?.roundId==selection.linkedRoundId
        })
        val existing=person?.let { p -> participants.firstOrNull { it.id==p.id } }
        require(existing==null || existing==person)
        require(person?.retired!=true && (person==null || existing!=null || participants.size<PARTICIPANT_LIMIT))
        val people=if(person!=null && existing==null) participants+person else participants
        val selected=if(selection==null) {
            require(isPrizeDrawable(round.label))
            WinnerRound(round,person?.id)
        } else {
            require(person==null && participants.getOrNull(selection.ticket-1)?.id==selection.participantId)
            require(selection.fixedPrize?.let(::isPrizeDrawable)!=false)
            if(selection.kind==DrawKind.MIXED_PRIZE) require(isPrizeDrawable(round.label))
            if(selection.kind!=DrawKind.MIXED_PRIZE) {
                val eligible=eligibleParticipants()
                require(eligible.size in 2..FREE_WHEEL_LIMIT && eligible.any { it.index+1==selection.ticket && it.value.id==selection.participantId })
            }
            WinnerRound(round,selection.participantId,selection.kind,selection.ticket,selection.fixedPrize,selection.linkedRoundId)
        }
        return copy(participants=people,winners=winners+selected)
    }

    /** Terminal transition is atomic with the journal, including legacy pending recovery. */
    fun capture(round: RoundRecord): EventOperations {
        require(round.status!=RoundStatus.PENDING && round.eventId==eventId)
        val previous=winnersById[round.roundId]
        if(previous!=null) {
            if(previous.round==round) return this
            require(previous.round.status==RoundStatus.PENDING && previous.round.copy(status=round.status)==round)
            return copy(winners=winners.map { if(it==previous) it.copy(round=round) else it })
        }
        require(canCapture(round.roundId))
        return copy(winners=winners+WinnerRound(round))
    }

    fun confirmedRound(id: String,history: List<RoundRecord>): RoundRecord? =
        (winnersById[id]?.round
            ?: legacyById[id]
            ?: history.singleOrNull { it.eventId==eventId && it.roundId==id })
            ?.takeIf { it.roundId.isNotBlank() && it.status==RoundStatus.REVEALED }

    fun delivered(giftId: String)=deliveredCounts[giftId] ?: 0
    /** Physical stock; use stock().availableForDraw for eligible prizes. */
    fun available(gift: EventGift)=gift.quantity-delivered(gift.id)
    fun referencedImages()=(gifts.mapNotNull { it.imageId }+listOfNotNull(branding.logoId)).toSet()
    fun apply(command: EventCommand,history: List<RoundRecord> = emptyList()): OperationResult {
        fun reject(error: OperationError)=OperationResult.Rejected(error)
        if(closed) return reject(OperationError.CLOSED)
        if(winners.any { it.round.status==RoundStatus.PENDING }) return reject(OperationError.ROUND)
        val next=when(command) {
            is EventCommand.SetDrawRules -> {
                if(winners.any { it.round.status==RoundStatus.PENDING } || awaitingMixedPrize()!=null) return reject(OperationError.ROUND)
                if(command.rules.fixedPrize?.let(::isPrizeDrawable)==false) return reject(OperationError.INVALID)
                copy(drawRules=command.rules)
            }
            is EventCommand.AddGift -> {
                if(gifts.size>=GIFT_LIMIT) return reject(OperationError.LIMIT)
                if(command.gift.retired || command.gift.previousLabels.isNotEmpty()) return reject(OperationError.INVALID)
                if(gifts.any { it.id==command.gift.id || it.matches(command.gift.label) }) return reject(OperationError.DUPLICATE)
                copy(gifts=gifts+command.gift)
            }
            is EventCommand.EditGift -> {
                val gift=gifts.find { it.id==command.giftId } ?: return reject(OperationError.MISSING)
                if(!safeText(command.label,40)) return reject(OperationError.INVALID)
                if(command.quantity !in 1..10000 || command.quantity<stock(gift).minimumQuantity) return reject(OperationError.STOCK)
                if(gifts.any { it.id!=gift.id && it.matches(command.label) }) return reject(OperationError.DUPLICATE)
                val previous=gift.allLabels-command.label
                if(previous.size>60) return reject(OperationError.LIMIT)
                copy(gifts=gifts.map { if(it.id==gift.id) gift.copy(label=command.label,quantity=command.quantity,previousLabels=previous) else it })
            }
            is EventCommand.SetGiftRetired -> {
                if(gifts.none { it.id==command.giftId }) return reject(OperationError.MISSING)
                copy(gifts=gifts.map { if(it.id==command.giftId) it.copy(retired=command.retired) else it })
            }
            is EventCommand.SetQuantity -> {
                val gift=gifts.find { it.id==command.giftId } ?: return reject(OperationError.MISSING)
                if(command.quantity !in 1..10000 || command.quantity<stock(gift).minimumQuantity) return reject(OperationError.STOCK)
                copy(gifts=gifts.map { if(it.id==gift.id) it.copy(quantity=command.quantity) else it })
            }
            is EventCommand.SetPhoto -> {
                if(gifts.none { it.id==command.giftId }) return reject(OperationError.MISSING)
                if(command.imageId!=null && !AssetRules.validId(command.imageId)) return reject(OperationError.INVALID)
                copy(gifts=gifts.map { if(it.id==command.giftId) it.copy(imageId=command.imageId) else it })
            }
            is EventCommand.Register -> {
                if(participants.size>=PARTICIPANT_LIMIT) return reject(OperationError.LIMIT)
                if(command.participant.retired) return reject(OperationError.INVALID)
                if(participants.any { it.id==command.participant.id }) return reject(OperationError.DUPLICATE)
                copy(participants=participants+command.participant)
            }
            is EventCommand.RegisterBatch -> {
                val batch=command.participants
                if(batch.isEmpty() || batch.any { it.retired }) return reject(OperationError.INVALID)
                if(batch.size>PARTICIPANT_LIMIT-participants.size) return reject(OperationError.LIMIT)
                val ids=participants.mapTo(HashSet()) { it.id }
                if(batch.any { !ids.add(it.id) }) return reject(OperationError.DUPLICATE)
                copy(participants=participants+batch)
            }
            is EventCommand.EditParticipant -> {
                if(participants.none { it.id==command.participantId }) return reject(OperationError.MISSING)
                if(!safeText(command.alias,60)) return reject(OperationError.INVALID)
                copy(participants=participants.map { if(it.id==command.participantId) it.copy(alias=command.alias) else it })
            }
            is EventCommand.SetParticipantRetired -> {
                if(participants.none { it.id==command.participantId }) return reject(OperationError.MISSING)
                copy(participants=participants.map { if(it.id==command.participantId) it.copy(retired=command.retired) else it })
            }
            is EventCommand.AssignWinner -> {
                if(deliveries.any { it.roundId==command.roundId }) return reject(OperationError.DUPLICATE)
                val round=confirmedRound(command.roundId,history) ?: return reject(OperationError.ROUND)
                val previous=winners.firstOrNull { it.round.roundId==command.roundId }
                if(previous?.kind==DrawKind.MIXED_PERSON) return reject(OperationError.ROUND)
                if(previous?.participantId!=null) {
                    return if(previous.participantId==command.participant.id &&
                        participants.any { it==command.participant }) OperationResult.Saved(this)
                        else reject(OperationError.DUPLICATE)
                }
                if(previous==null && winners.size>=WINNER_LIMIT-(if(awaitingMixedPrize()!=null) 1 else 0)) return reject(OperationError.LIMIT)
                val existing=participants.firstOrNull { it.id==command.participant.id }
                if(existing!=null && existing!=command.participant) return reject(OperationError.DUPLICATE)
                if(command.participant.retired || existing?.retired==true) return reject(OperationError.INVALID)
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
                val prize=if(previous==null) round.label else previous.prizeLabel
                if(!gift.matches(prize) || command.time<0) return reject(OperationError.ROUND)
                if(available(gift)<=0) return reject(OperationError.STOCK)
                copy(deliveries=deliveries+GiftDelivery(round.roundId,gift.id,command.participantId,checkNotNull(prize),command.time),
                    winners=winners.map { if(it.round.roundId==round.roundId) it.copy(participantId=command.participantId) else it })
            }
            is EventCommand.Branding -> copy(branding=command.value)
            is EventCommand.Close -> {
                if(command.time<0) return reject(OperationError.INVALID)
                if(winners.any { it.round.status==RoundStatus.PENDING } || awaitingMixedPrize()!=null) return reject(OperationError.ROUND)
                copy(closedAt=command.time)
            }
        }
        return OperationResult.Saved(next)
    }
    /** Codes only: participant aliases are not included in the exported report. */
    fun report(title: String): List<List<String>> = buildList {
        add(listOf("Tipo","Evento","ID","Etiqueta","Cantidad total","Entregadas","Disponibles","ID participante","ID ronda","Fecha UTC ms","Estado","Modalidad","Número gratuito","Ronda vinculada","Reservadas","Adjudicadas pendientes","Disponibles para sortear","Faltantes","Histórico sin ID"))
        add(listOf("EVENTO",title,eventId,"","","","","","",closedAt?.toString() ?: "",if(closed) "CERRADO" else "ABIERTO"))
        val deliveredCounts=deliveries.groupingBy { it.giftId }.eachCount()
        val deliveredRounds=deliveries.mapTo(HashSet()) { it.roundId }
        gifts.forEach { gift ->
            val count=deliveredCounts[gift.id] ?: 0
            val stock=stock(gift)
            add(listOf("OBSEQUIO",title,gift.id,gift.label,gift.quantity.toString(),count.toString(),(gift.quantity-count).toString(),"","","",if(gift.retired) "RETIRADO" else "ACTIVO","","","",
                stock.reserved.toString(),stock.awarded.toString(),stock.availableForDraw.toString(),stock.shortage.toString(),stock.withoutId.toString()))
        }
        participants.forEachIndexed { index,person -> add(listOf("PARTICIPANTE",title,person.id,"","","","","","","",if(person.retired) "RETIRADO" else "REGISTRADO","",(index+1).toString(),"")) }
        winners.forEach { w ->
            val state=when {
                w.round.status==RoundStatus.PENDING -> "PENDIENTE"
                w.round.status==RoundStatus.RECOVERED -> "RECUPERADO"
                w.round.roundId in deliveredRounds -> "ENTREGADO"
                w.kind==DrawKind.MIXED_PERSON -> "PARTICIPANTE SELECCIONADO"
                w.participantId!=null -> "ADJUDICADO"
                else -> "SIN ASIGNAR"
            }
            add(listOf("RESULTADO",title,"",w.prizeLabel ?: w.round.label,"","","",w.participantId.orEmpty(),w.round.roundId,w.round.time.toString(),state,w.kind.name,w.ticket?.toString().orEmpty(),w.linkedRoundId.orEmpty()))
        }
        val archivedIds=winners.mapTo(HashSet()) { it.round.roundId }
        legacyAwards.filter { it.roundId.isBlank() || it.roundId !in archivedIds }.forEach { row ->
            add(listOf("RESULTADO HISTÓRICO",title,"",row.label,"","","","",row.roundId,row.time.toString(),if(row.roundId in deliveredRounds) "ENTREGADO" else if(row.roundId.isBlank()) "SIN ID" else "SIN ASIGNAR"))
        }
        deliveries.forEach { add(listOf("ENTREGA",title,it.giftId,it.resultLabel,"","1","",it.participantId,it.roundId,it.time.toString(),"ENTREGADO")) }
    }.map { row -> row+List(19-row.size){""} }
}
