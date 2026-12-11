package pe.ruletea.engine

enum class SetupStep { MODE, PRIZES, PEOPLE, REVIEW }
enum class SetupIssue { CLOSED, PENDING, ARCHIVE_FULL, FIXED_PRIZE, PRIZE_SLOTS, NO_PEOPLE, ONE_PERSON, TOO_MANY, PLAN_UNAVAILABLE }

/** Advisory readiness only. The authoritative repository and stage guards still decide whether a draw can start. */
fun EventOperations.setupIssue(step: SetupStep,wheel: WheelConfig): SetupIssue? {
    if(closed) return SetupIssue.CLOSED
    if(winners.any { it.round.status==RoundStatus.PENDING }) return SetupIssue.PENDING
    if(step==SetupStep.MODE) return null
    val fixed=drawRules.mode==DrawMode.NUMBERS || drawRules.mode==DrawMode.PARTICIPANTS
    if(fixed && fixedPrizeFor(wheel)==null) return SetupIssue.FIXED_PRIZE
    if(!fixed && prizeSegments(wheel).size<2) return SetupIssue.PRIZE_SLOTS
    if(step==SetupStep.PRIZES) return null
    if(drawRules.mode!=DrawMode.PRIZES && awaitingMixedPrize()==null) {
        when(eligibleParticipants().size) {
            0 -> return SetupIssue.NO_PEOPLE
            1 -> return SetupIssue.ONE_PERSON
            in 61..Int.MAX_VALUE -> return SetupIssue.TOO_MANY
        }
    }
    if(step==SetupStep.PEOPLE) return null
    if(winners.size>=EventOperations.WINNER_LIMIT) return SetupIssue.ARCHIVE_FULL
    return if(drawPlan(wheel)==null) SetupIssue.PLAN_UNAVAILABLE else null
}
