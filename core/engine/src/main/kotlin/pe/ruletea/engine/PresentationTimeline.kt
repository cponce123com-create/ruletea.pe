package pe.ruletea.engine

enum class ShowPhase { INTRO, LAUNCH, CRUISE, BRAKE, REVEAL, CELEBRATION, COMPLETE }
data class ShowFrame(val phase: ShowPhase, val phaseProgress: Float, val spinProgress: Float, val introSecondsLeft: Int)

class PresentationTimeline(val timing: ShowTiming) {
    private val durations=listOf(timing.intro,timing.launch,timing.cruise,timing.brake,timing.reveal,timing.celebration)
    init { require(durations.all { it>0 }) }
    fun frame(elapsedMs: Long): ShowFrame {
        val time=elapsedMs.coerceIn(0L,timing.total)
        val spin=((time-timing.intro).toFloat()/timing.spin.toFloat()).coerceIn(0f,1f)
        val introLeft=((timing.intro-time).coerceAtLeast(0L)+999L)/1000L
        var boundary=0L
        for(i in durations.indices) {
            val end=boundary+durations[i]
            if(time<end) return ShowFrame(ShowPhase.entries[i],(time-boundary).toFloat()/durations[i].toFloat(),spin,introLeft.toInt())
            boundary=end
        }
        return ShowFrame(ShowPhase.COMPLETE,1f,1f,0)
    }
    fun wheelFraction(elapsedMs: Long): Float {
        val f=frame(elapsedMs)
        return SpinMotion.distance(f.spinProgress,timing.launch.toFloat()/timing.spin,timing.cruise.toFloat()/timing.spin)
    }
}
