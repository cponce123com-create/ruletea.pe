package pe.ruletea.engine

/** A free draw has no purchase, stake, payment or weighted tickets. */
enum class DrawMode { PRIZES, PARTICIPANTS, NUMBERS, MIXED }
enum class DrawKind { PRIZE, PARTICIPANT, NUMBER, MIXED_PERSON, MIXED_PRIZE }

data class DrawRules(val mode: DrawMode=DrawMode.PRIZES,val fixedPrize: String?=null) {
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
    val fixedPrize: String?=null,val linkedRoundId: String?=null) {
    init { require(options.size==wheel.segments.size) }
    val automatic get()=kind!=DrawKind.PRIZE
    fun selection(recordLabel: String): DrawSelection? {
        if(!automatic) return null
        val option=options.firstOrNull { it.recordLabel==recordLabel } ?: return null
        return DrawSelection(kind,checkNotNull(option.participantId),checkNotNull(option.ticket),fixedPrize,linkedRoundId)
    }
}

const val FREE_WHEEL_LIMIT=60

/** Same roster order in the preview and repository. Never silently drop assigned entries. */
fun EventOperations.drawPlan(prizeWheel: WheelConfig): DrawPlan? {
    if(closed || winners.size>=EventOperations.WINNER_LIMIT || winners.any { it.round.status==RoundStatus.PENDING }) return null
    val mode=drawRules.mode
    if(mode==DrawMode.PRIZES)
        return DrawPlan(prizeWheel,DrawKind.PRIZE,prizeWheel.segments.map { DrawOption(it.label) })
    val fixed=drawRules.fixedPrize
    if(fixed!=null && prizeWheel.segments.none { it.label==fixed }) return null
    if(mode==DrawMode.MIXED) {
        val awaiting=awaitingMixedPrize()
        if(awaiting!=null) {
            val person=checkNotNull(awaiting.participantId)
            val ticket=checkNotNull(awaiting.ticket)
            return DrawPlan(prizeWheel,DrawKind.MIXED_PRIZE,
                prizeWheel.segments.map { DrawOption(it.label,person,ticket) },linkedRoundId=awaiting.round.roundId)
        }
        // Reserve capacity for both stages; never leave a confirmed participant without space for a prize.
        if(winners.size>EventOperations.WINNER_LIMIT-2) return null
    }
    if(participants.size !in 2..FREE_WHEEL_LIMIT) return null
    val kind=when(mode) {
        DrawMode.PARTICIPANTS -> DrawKind.PARTICIPANT
        DrawMode.NUMBERS -> DrawKind.NUMBER
        DrawMode.MIXED -> DrawKind.MIXED_PERSON
        DrawMode.PRIZES -> error("unreachable")
    }
    val options=participants.mapIndexed { index,person ->
        val ticket=index+1
        val code=ticket.toString().padStart(2,'0')
        DrawOption(if(kind==DrawKind.NUMBER) "Número "+code else "Participante "+code,person.id,ticket)
    }
    val segments=participants.mapIndexed { index,person ->
        val number=(index+1).toString().padStart(2,'0')
        // Names are shown only in the explicitly selected public names mode.
        val label=if(kind==DrawKind.PARTICIPANT) number+" · "+person.alias.take(35) else number
        Segment(label,prizeWheel.segments[index%prizeWheel.segments.size].color)
    }
    return DrawPlan(prizeWheel.copy(segments=segments),kind,options,fixedPrize=fixed)
}
