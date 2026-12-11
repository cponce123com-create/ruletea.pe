package pe.ruletea.engine

/** All deadlines refer to elapsedRealtime within the authenticated boot epoch, never wall time. */
data class PinAttemptState(val failures: Int=0,val blockedUntil: Long=0,val level: Int=0,val boot: Int=-1) {
    init {
        require(failures in 0 until MAX_FAILURES && blockedUntil>=0 && level in 0..MAX_LEVEL && boot>=-1)
        require(blockedUntil==0L || (level>0 && failures==0))
    }

    fun remainingSeconds(now: Long): Long {
        require(now>=0)
        return if(now>=blockedUntil) 0 else ((blockedUntil-now).coerceAtMost(delayFor(level))+999)/1000
    }

    /** On reboot or unknown boot identity, conservatively restart any recorded lock. */
    fun forBoot(current: Int,now: Long): PinAttemptState {
        require(current>=-1 && now in 0..Long.MAX_VALUE-MAX_BLOCK_MS)
        if(current>=0 && current==boot) return this
        return copy(boot=current,blockedUntil=if(blockedUntil==0L) 0 else now+delayFor(level))
    }

    fun afterAttempt(success: Boolean,now: Long): PinAttemptState {
        require(now in 0..Long.MAX_VALUE-MAX_BLOCK_MS)
        if(remainingSeconds(now)>0) return this
        if(success) return PinAttemptState(boot=boot)
        val next=failures+1
        if(next<MAX_FAILURES) return copy(failures=next,blockedUntil=0)
        val strike=(level+1).coerceAtMost(MAX_LEVEL)
        return PinAttemptState(0,now+delayFor(strike),strike,boot)
    }

    companion object {
        const val MAX_FAILURES=5
        const val BLOCK_MS=60_000L
        const val MAX_BLOCK_MS=900_000L
        const val MAX_LEVEL=5
        fun delayFor(level: Int): Long {
            require(level in 0..MAX_LEVEL)
            return if(level==0) 0 else (BLOCK_MS shl (level-1)).coerceAtMost(MAX_BLOCK_MS)
        }
        /** The v1 timestamp is civil time and cannot prove that a wait expired. */
        fun fromLegacy(failures: Int,wallDeadline: Long,boot: Int,now: Long): PinAttemptState {
            require(failures in 0 until MAX_FAILURES && wallDeadline>=0 && boot>=-1 && now in 0..Long.MAX_VALUE-MAX_BLOCK_MS)
            return if(wallDeadline>0) PinAttemptState(0,now+BLOCK_MS,1,boot) else PinAttemptState(failures=failures,boot=boot)
        }
    }
}
