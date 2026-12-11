package pe.ruletea.engine

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.*

class RemoteSessionGateTest {
    @Test fun approvalExpiryRevocationAndReplacement() {
        var clock=100L
        val gate=RemoteSessionGate { clock }
        assertEquals(RemoteDecision.NO_SESSION,gate.accept(ByteArray(32),1,RemoteAction.START))
        val credential=gate.approve(1000)
        val token=credential.copyForAuthenticatedTransport()
        assertEquals(32,token.size)
        assertEquals("RemoteCredential(redacted)",credential.toString())
        token[0]=(token[0].toInt() xor 1).toByte()
        assertEquals(RemoteDecision.UNAUTHORIZED,gate.accept(token,1,RemoteAction.MUTE))
        val valid=credential.copyForAuthenticatedTransport()
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(valid,1,RemoteAction.MUTE))
        assertTrue(gate.state().muted)
        clock+=1000
        assertEquals(RemoteDecision.EXPIRED,gate.accept(valid,2,RemoteAction.UNMUTE))
        assertEquals(RemoteDecision.NO_SESSION,gate.accept(valid,2,RemoteAction.UNMUTE))
        val second=gate.approve().copyForAuthenticatedTransport()
        val third=gate.approve().copyForAuthenticatedTransport()
        assertEquals(RemoteDecision.UNAUTHORIZED,gate.accept(second,1,RemoteAction.UNMUTE))
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(third,1,RemoteAction.UNMUTE))
        gate.revoke()
        assertEquals(RemoteDecision.NO_SESSION,gate.accept(third,2,RemoteAction.START))
        assertFailsWith<IllegalArgumentException>{gate.approve(0)}
    }
    @Test fun replayAndBusyRequestsNeverStartAnotherRound() {
        val gate=RemoteSessionGate { 0L }
        val token=gate.approve().copyForAuthenticatedTransport()
        assertEquals(RemoteDecision.REPLAY,gate.accept(token,2,RemoteAction.START))
        assertEquals(RemoteDecision.NOT_READY,gate.accept(token,1,RemoteAction.START))
        gate.hostReady(true)
        assertEquals(RemoteDecision.REPLAY,gate.accept(token,1,RemoteAction.START))
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,2,RemoteAction.START))
        assertEquals(RemoteDecision.BUSY,gate.accept(token,3,RemoteAction.START))
        assertEquals(RemoteDecision.BUSY,gate.hostStart())
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,4,RemoteAction.PAUSE_STARTS))
        assertTrue(gate.state().running)
        gate.hostRoundFinished()
        assertEquals(RemoteDecision.PAUSED,gate.accept(token,5,RemoteAction.START))
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,6,RemoteAction.RESUME_STARTS))
        assertEquals(RemoteDecision.ACCEPTED,gate.hostStart())
        gate.hostReset()
        assertEquals(HostControlState(),gate.state())
        assertEquals(RemoteDecision.NO_SESSION,gate.accept(token,7,RemoteAction.START))
    }
    @Test fun concurrentLocalStartsReserveExactlyOneRound() {
        val gate=RemoteSessionGate { 0L }
        gate.hostReady(true)
        val pool=Executors.newFixedThreadPool(8)
        val start=CountDownLatch(1)
        try {
            val requests=List(64) { pool.submit<RemoteDecision> { start.await();gate.hostStart() } }
            start.countDown()
            val results=requests.map { it.get(5,TimeUnit.SECONDS) }
            assertEquals(1,results.count { it==RemoteDecision.ACCEPTED })
            assertEquals(63,results.count { it==RemoteDecision.BUSY })
        } finally { pool.shutdownNow() }
    }
    @Test fun clockRollbackAndMalformedCredentialsFailClosed() {
        var now=5000L
        val gate=RemoteSessionGate { now }
        val token=gate.approve().copyForAuthenticatedTransport()
        assertEquals(RemoteDecision.UNAUTHORIZED,gate.accept(ByteArray(31),1,RemoteAction.START))
        assertEquals(RemoteDecision.REPLAY,gate.accept(token,Long.MAX_VALUE,RemoteAction.START))
        now=4999L
        assertEquals(RemoteDecision.EXPIRED,gate.accept(token,1,RemoteAction.START))
    }
    @Test fun repeatedStatusAndStartRequestsKeepSingleReservationAcrossHundredRounds() {
        val gate=RemoteSessionGate { 100L }
        gate.approve().use { credential ->
            val token=credential.copyForAuthenticatedTransport()
            try {
                gate.hostReady(true)
                val ready=gate.state()
                repeat(1000) { gate.hostReady(true) }
                assertSame(ready,gate.state())
                var seq=0L
                repeat(100) {
                    assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,++seq,RemoteAction.START))
                    repeat(10) {
                        assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,++seq,RemoteAction.STATUS))
                        assertEquals(RemoteDecision.BUSY,gate.hostStart())
                    }
                    assertEquals(RemoteDecision.BUSY,gate.accept(token,++seq,RemoteAction.START))
                    assertEquals(RemoteDecision.REPLAY,gate.accept(token,seq,RemoteAction.START))
                    gate.hostRoundFinished()
                    val idle=gate.state()
                    gate.hostRoundFinished()
                    assertSame(idle,gate.state())
                }
                assertFalse(gate.state().running)
            } finally { token.fill(0) }
        }
        gate.revoke()
    }
}
