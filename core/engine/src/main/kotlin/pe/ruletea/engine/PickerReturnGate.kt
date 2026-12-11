package pe.ruletea.engine

/** A one-shot grant for a system document-picker callback, never a general background grace period. */
class PickerReturnGate(private val graceMs: Long=30_000) {
    init { require(graceMs in 1..30_000) }
    private data class Pending(val kind: String,val started: Long)
    private var pending: Pending?=null

    fun begin(kind: String,now: Long,authenticated: Boolean): Boolean {
        require(kind.isNotBlank() && now>=0)
        if(!authenticated || pending!=null) return false
        pending=Pending(kind,now)
        return true
    }

    fun complete(kind: String,now: Long,started: Boolean,deviceUnlocked: Boolean): Boolean {
        require(now>=0)
        val value=pending ?: return false
        if(value.kind!=kind) { cancel();return false }
        pending=null
        return started && deviceUnlocked && now>=value.started && now-value.started<=graceMs
    }

    fun cancel() { pending=null }
}
