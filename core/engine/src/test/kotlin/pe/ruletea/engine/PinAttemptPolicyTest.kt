package pe.ruletea.engine

import kotlin.test.*

class PinAttemptPolicyTest {
    @Test fun fiveFailuresEscalateUntilSuccessAndBlockedAttemptsCannotReset() {
        var state=PinAttemptState(boot=3)
        var now=1000L
        for(level in 1..6) {
            repeat(4) { state=state.afterAttempt(false,now) }
            assertEquals(4,state.failures)
            assertEquals(0L,state.remainingSeconds(now))
            state=state.afterAttempt(false,now)
            val expected=listOf(60L,120L,240L,480L,900L,900L)[level-1]
            assertEquals(expected,state.remainingSeconds(now))
            assertEquals(state,state.afterAttempt(true,now+1))
            assertEquals(state,state.afterAttempt(false,now+1))
            now+=expected*1000
            assertEquals(0L,state.remainingSeconds(now))
        }
        assertEquals(PinAttemptState(boot=3),state.afterAttempt(true,now))
    }

    @Test fun sameBootDoesNotRestartButRebootOrUnknownBootCannotBypass() {
        val locked=PinAttemptState(0,61_000,1,7)
        assertEquals(locked,locked.forBoot(7,60_000))
        assertEquals(1L,locked.forBoot(7,60_000).remainingSeconds(60_000))
        assertEquals(60L,locked.forBoot(8,10).remainingSeconds(10))
        assertEquals(60L,locked.forBoot(-1,100_000).remainingSeconds(100_000))
        assertEquals(60L,locked.copy(boot=-1).forBoot(-1,100_000).remainingSeconds(100_000))
        val pending=PinAttemptState(3,0,2,7)
        assertEquals(pending.copy(boot=8),pending.forBoot(8,10))
    }

    @Test fun migrationAndInvalidInputs() {
        assertEquals(PinAttemptState(3,0,0,2),PinAttemptState.fromLegacy(3,0,2,10))
        val migrated=PinAttemptState.fromLegacy(0,1,2,10)
        assertEquals(60L,migrated.remainingSeconds(10))
        assertEquals(PinAttemptState(boot=2),migrated.afterAttempt(true,60_010))
        assertFailsWith<IllegalArgumentException> { PinAttemptState(5) }
        assertFailsWith<IllegalArgumentException> { PinAttemptState(blockedUntil=-1) }
        assertFailsWith<IllegalArgumentException> { PinAttemptState(blockedUntil=1) }
        assertFailsWith<IllegalArgumentException> { PinAttemptState().afterAttempt(false,Long.MAX_VALUE) }
        assertFailsWith<IllegalArgumentException> { PinAttemptState().forBoot(-2,0) }
        assertFailsWith<IllegalArgumentException> { PinAttemptState.fromLegacy(0,-1,2,10) }
    }
}
