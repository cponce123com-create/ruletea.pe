package pe.ruletea.engine

import java.security.MessageDigest
import java.security.SecureRandom

/** Transport-neutral host gate. No socket, pairing UI or TLS implementation lives here.
 * A trusted host must approve a session only after authenticated pairing.
 */
enum class RemoteAction { START, PAUSE_STARTS, RESUME_STARTS, MUTE, UNMUTE, STATUS }
enum class RemoteDecision { ACCEPTED, NO_SESSION, EXPIRED, UNAUTHORIZED, REPLAY, BUSY, PAUSED, NOT_READY }

data class HostControlState(val ready: Boolean=false,val running: Boolean=false,
    val paused: Boolean=false,val muted: Boolean=false)

/** The credential is deliberately not a data class: its default representation contains no secret. */
class RemoteCredential internal constructor(private val bytes: ByteArray): AutoCloseable {
    fun copyForAuthenticatedTransport(): ByteArray=bytes.copyOf()
    override fun close() { bytes.fill(0) }
    override fun toString()="RemoteCredential(redacted)"
}

class RemoteSessionGate(private val elapsedMillis: ()->Long) {
    private class Session(val token: ByteArray,val issued: Long,val ttl: Long,var sequence: Long=0)
    private var session: Session?=null
    private var control=HostControlState()
    private val random=SecureRandom()

    /** Only callable from the trusted host approval flow, never from an incoming command. */
    @Synchronized fun approve(ttlMillis: Long=15*60*1000L): RemoteCredential {
        require(ttlMillis in 1000L..60*60*1000L)
        revoke()
        val token=ByteArray(32).also(random::nextBytes)
        session=Session(token,elapsedMillis(),ttlMillis)
        return RemoteCredential(token.copyOf())
    }
    @Synchronized fun revoke() {
        session?.token?.fill(0)
        session=null
    }
    @Synchronized fun state()=control

    /** The host, not the remote caller, owns readiness and round completion. */
    @Synchronized fun hostReady(value: Boolean) { if(control.ready!=value) control=control.copy(ready=value) }
    @Synchronized fun hostStart(): RemoteDecision=start()
    @Synchronized fun hostRoundFinished() { if(control.running) control=control.copy(running=false) }
    @Synchronized fun hostReset() { revoke();control=HostControlState() }
    @Synchronized fun hostReleaseRemote() { revoke();control=control.copy(paused=false,muted=false) }

    private fun start(): RemoteDecision {
        if(control.running) return RemoteDecision.BUSY
        if(control.paused) return RemoteDecision.PAUSED
        if(!control.ready) return RemoteDecision.NOT_READY
        // Reserve the start before leaving the synchronized gate.
        control=control.copy(running=true)
        return RemoteDecision.ACCEPTED
    }

    /** Every authenticated in-order request is consumed, even if the host is busy.
     * A transport must bound frame size/rate and run host actions on a single actor.
     */
    @Synchronized fun accept(token: ByteArray,sequence: Long,action: RemoteAction): RemoteDecision {
        val active=session ?: return RemoteDecision.NO_SESSION
        val age=elapsedMillis()-active.issued
        if(age<0 || age>=active.ttl) { revoke();return RemoteDecision.EXPIRED }
        if(token.size!=32 || !MessageDigest.isEqual(active.token,token)) return RemoteDecision.UNAUTHORIZED
        if(active.sequence==Long.MAX_VALUE || sequence!=active.sequence+1) return RemoteDecision.REPLAY
        active.sequence=sequence
        return when(action) {
            RemoteAction.START -> start()
            RemoteAction.PAUSE_STARTS -> { control=control.copy(paused=true);RemoteDecision.ACCEPTED }
            RemoteAction.RESUME_STARTS -> { control=control.copy(paused=false);RemoteDecision.ACCEPTED }
            RemoteAction.MUTE -> { control=control.copy(muted=true);RemoteDecision.ACCEPTED }
            RemoteAction.UNMUTE -> { control=control.copy(muted=false);RemoteDecision.ACCEPTED }
            RemoteAction.STATUS -> RemoteDecision.ACCEPTED
        }
    }
}
