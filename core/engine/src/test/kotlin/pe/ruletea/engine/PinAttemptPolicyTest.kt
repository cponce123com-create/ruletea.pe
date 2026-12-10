package pe.ruletea.engine

import kotlin.test.*

class PinAttemptPolicyTest {
    @Test fun fiveFailuresLockAndDoNotResetWhileBlocked() {
        var state=PinAttemptState()
        repeat(4) { state=state.afterAttempt(false,1000L) }
        assertEquals(4,state.failures)
        assertEquals(0L,state.remainingSeconds(1000))
        state=state.afterAttempt(false,1000L)
        assertEquals(60L,state.remainingSeconds(1000))
        assertEquals(1L,state.remainingSeconds(60999))
        assertEquals(state,state.afterAttempt(true,2000))
        assertEquals(state,state.afterAttempt(false,2000))
        assertEquals(0L,state.remainingSeconds(61000))
        assertEquals(PinAttemptState(1),state.afterAttempt(false,61000))
        assertEquals(PinAttemptState(),state.afterAttempt(true,61000))
    }
    @Test fun successfulAuthenticationClearsFailures() {
        assertEquals(PinAttemptState(),PinAttemptState(3).afterAttempt(true,100))
    }
    @Test fun invalidAndExtremeClockInputs() {
        assertFailsWith<IllegalArgumentException> { PinAttemptState(5) }
        assertFailsWith<IllegalArgumentException> { PinAttemptState(blockedUntil=-1) }
        assertFailsWith<IllegalArgumentException> { PinAttemptState().afterAttempt(false,Long.MAX_VALUE) }
        assertEquals(60L,PinAttemptState(blockedUntil=100_000).remainingSeconds(0))
    }
}
