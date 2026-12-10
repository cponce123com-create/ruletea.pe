package pe.ruletea.engine

/** Pure local throttling policy. The caller provides a clock and persists every transition. */
data class PinAttemptState(val failures: Int=0, val blockedUntil: Long=0) {
    init { require(failures in 0 until MAX_FAILURES && blockedUntil>=0) }
    fun remainingSeconds(now: Long): Long {
        require(now>=0)
        return if(now>=blockedUntil) 0 else ((blockedUntil-now).coerceAtMost(BLOCK_MS)+999)/1000
    }
    fun afterAttempt(success: Boolean, now: Long): PinAttemptState {
        require(now>=0 && now<=Long.MAX_VALUE-BLOCK_MS)
        if(remainingSeconds(now)>0) return this
        if(success) return PinAttemptState()
        val next=failures+1
        return if(next>=MAX_FAILURES) PinAttemptState(blockedUntil=now+BLOCK_MS) else PinAttemptState(next)
    }
    companion object {
        const val MAX_FAILURES=5
        const val BLOCK_MS=60_000L
    }
}
