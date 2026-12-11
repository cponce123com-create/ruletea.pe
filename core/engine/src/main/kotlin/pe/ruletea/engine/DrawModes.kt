package pe.ruletea.engine

/** A free draw has no purchase, stake, payment or weighted tickets. */
enum class DrawMode { PRIZES, PARTICIPANTS, NUMBERS, MIXED }
enum class DrawKind { PRIZE, PARTICIPANT, NUMBER, MIXED_PERSON, MIXED_PRIZE }

data class DrawRules(val mode: DrawMode=DrawMode.PRIZES,val fixedPrize: String?=null,val excludeWinners: Boolean=true) {
    init {
        val fixed=mode==DrawMode.PARTICIPANTS || mode==DrawMode.NUMBERS
        require(if(fixed) fixedPrize!=null && fixedPrize.isNotBlank() && fixedPrize.length<=40 &&
            fixedPrize==fixedPrize.trim() && fixedPrize.none { it.isISOControl() } else fixedPrize==null)
    }
}

/** Participant labels are public codes in the journal even when the organizer chooses a names wheel. */
data class DrawOption(val recordLabel: String,val participantId: String?=null,val ticket: Int?=null)
data class DrawSelection(val kind: DrawKind,val participantId: String,val ticket: Int,
    val fixedPrize: String?=null,val linkedRoundId: String?=null)
data class DrawPlan(val wheel: WheelConfig,val kind: DrawKind,val options: List<DrawOption>,
    val fixedPrize: String?=null,val linkedRoundId: String?=null,val fixedPrizeImageId: String?=null) {
    init { require(options.size==wheel.segments.size) }
    val automatic get()=kind!=DrawKind.PRIZE
    fun selection(recordLabel: String): DrawSelection? {
        if(!automatic) return null
        val option=options.firstOrNull { it.recordLabel==recordLabel } ?: return null
        return DrawSelection(kind,checkNotNull(option.participantId),checkNotNull(option.ticket),fixedPrize,linkedRoundId)
    }
}

const val FREE_WHEEL_LIMIT=60

/** Project eligible prizes only. Slot-specific photos take precedence over the catalog default. */
fun EventOperations.prizeSegments(wheel: WheelConfig): List<Segment> = wheel.segments.mapNotNull { slot ->
    val gift=giftForLabel(slot.label)
    if(gift!=null && (gift.retired || stock(gift).availableForDraw==0)) null
    else if(gift==null) slot
    else slot.copy(label=gift.label,imageId=slot.imageId ?: gift.imageId)
}

/** A rename must not absorb an unrelated slot that happens to have the requested name. */
fun EventOperations.giftRenameConflicts(wheel: WheelConfig,giftId: String,label: String): Boolean =
    gifts.any { it.id==giftId } && giftForLabel(label)?.id!=giftId &&
        (wheel.segments.any { it.label==label } || winners.any { it.prizeLabel==label } || legacyAwards.any { it.label==label })

fun EventOperations.fixedPrizeFor(wheel: WheelConfig,label: String?=drawRules.fixedPrize): String? {
    val prize=label?.let(::resolvedPrizeLabel) ?: return null
    return prize.takeIf { candidate -> prizeSegments(wheel).any { it.label==candidate } }
}

/** Same original tickets in the preview and repository. Never silently truncate eligible entries. */
fun EventOperations.drawPlan(prizeWheel: WheelConfig): DrawPlan? {
    if(closed || winners.size>=EventOperations.WINNER_LIMIT || winners.any { it.round.status==RoundStatus.PENDING }) return null
    val mode=drawRules.mode
    val prizes=prizeSegments(prizeWheel)
    val availableWheel=if(prizes.size>=2) prizeWheel.copy(segments=prizes) else null
    if(mode==DrawMode.PRIZES) {
        val wheel=availableWheel ?: return null
        return DrawPlan(wheel,DrawKind.PRIZE,wheel.segments.map { DrawOption(it.label) })
    }
    val fixed=drawRules.fixedPrize?.let(::resolvedPrizeLabel)?.takeIf { candidate -> prizes.any { it.label==candidate } }
    if(drawRules.fixedPrize!=null && fixed==null) return null
    if(mode==DrawMode.MIXED) {
        val wheel=availableWheel ?: return null
        val awaiting=awaitingMixedPrize()
        if(awaiting!=null) {
            val person=checkNotNull(awaiting.participantId)
            val ticket=checkNotNull(awaiting.ticket)
            return DrawPlan(wheel,DrawKind.MIXED_PRIZE,
                wheel.segments.map { DrawOption(it.label,person,ticket) },linkedRoundId=awaiting.round.roundId)
        }
        // Reserve capacity for both stages; never leave a confirmed participant without space for a prize.
        if(winners.size>EventOperations.WINNER_LIMIT-2) return null
    }
    val eligible=eligibleParticipants()
    if(eligible.size !in 2..FREE_WHEEL_LIMIT) return null
    val kind=when(mode) {
        DrawMode.PARTICIPANTS -> DrawKind.PARTICIPANT
        DrawMode.NUMBERS -> DrawKind.NUMBER
        DrawMode.MIXED -> DrawKind.MIXED_PERSON
        DrawMode.PRIZES -> error("unreachable")
    }
    val options=eligible.map { (index,person) ->
        val ticket=index+1
        val code=ticket.toString().padStart(2,'0')
        DrawOption(if(kind==DrawKind.NUMBER) "Número "+code else "Participante "+code,person.id,ticket)
    }
    val segments=eligible.mapIndexed { position,entry ->
        val number=(entry.index+1).toString().padStart(2,'0')
        // Names are shown only in the explicitly selected public names mode.
        val label=if(kind==DrawKind.PARTICIPANT) number+" · "+entry.value.alias.take(40-number.length-3) else number
        Segment(label,prizeWheel.segments[position%prizeWheel.segments.size].color)
    }
    return DrawPlan(prizeWheel.copy(segments=segments),kind,options,fixedPrize=fixed,
        fixedPrizeImageId=prizes.firstOrNull { it.label==fixed }?.imageId)
}
