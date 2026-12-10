package pe.ruletea.app

import android.content.Context
import android.os.SystemClock
import android.os.Looper
import java.io.Closeable
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.selects.onTimeout
import kotlin.coroutines.EmptyCoroutineContext
import pe.ruletea.engine.*

/** Closing the lease interrupts blocked accept/read and handles cancellation during setup. */
internal open class RemoteLease: Closeable {
    private val resources=mutableListOf<Closeable>()
    @Volatile private var stopped=false
    val closed get()=stopped
    protected fun <T: Closeable> attach(resource: T): T {
        synchronized(this) {
            if(!stopped) { resources.add(resource);return resource }
        }
        runCatching { resource.close() }
        throw CancellationException("Remote lease closed")
    }
    override fun close() {
        val closing=synchronized(this) {
            if(stopped) return
            stopped=true
            resources.toList().also { resources.clear() }
        }
        // Raw sockets are registered before their TLS wrappers.
        val cleanup=Runnable { closing.forEach { runCatching { it.close() } } }
        if(Looper.myLooper()==Looper.getMainLooper()) Dispatchers.IO.dispatch(EmptyCoroutineContext,cleanup) else cleanup.run()
    }
}

/** One listener, one invitation, one connection. No background service or automatic reconnection. */
internal class RemoteHostTransport: RemoteLease() {
    suspend fun run(context: Context,onInvite: (String)->Unit,onConfirm: suspend ()->RemoteCredential?,
        onConnected: ()->Unit,onRequest: (ByteArray,LanRequest)->LanStatus) = withContext(Dispatchers.IO) {
        coroutineScope {
            val invitationDeadline=launch { delay(120_000);close() }
            var sessionDeadline: Job?=null
            var identity: RemoteTlsIdentity?=null
            var invitation: LanInvitation?=null
            var token: ByteArray?=null
            try {
                val link=WifiLan.find(context)
                val tls=RemoteTlsIdentity.create().also { identity=it }
                val server=attach(tls.context.serverSocketFactory.createServerSocket() as SSLServerSocket)
                RemoteTls.configure(server)
                server.bind(InetSocketAddress(link.address,0),1)
                server.soTimeout=1000
                val invite=LanInvitation.create(link.address.address,server.localPort,tls.fingerprint).also { invitation=it }
                withContext(Dispatchers.Main.immediate) { if(!closed) onInvite(invite.code()) }
                var accepted: SSLSocket?=null
                while(accepted==null) {
                    check(!closed && link.current())
                    try { accepted=attach(server.accept() as SSLSocket) }
                    catch(_: SocketTimeoutException) { currentCoroutineContext().ensureActive() }
                }
                val socket=checkNotNull(accepted)
                server.close() // no second peer, even after an invalid proof
                check(link.accepts(socket.inetAddress) && link.current())
                socket.soTimeout=5000
                RemoteTls.configure(socket)
                socket.startHandshake()
                val input=socket.inputStream
                val output=socket.outputStream
                val proof=LanWire.readProof(input)
                val valid=try { invite.matchesProof(proof) } finally { proof.fill(0);invite.close() }
                check(valid && !closed && link.current())
                val credential=withContext(Dispatchers.Main.immediate) { if(!closed) onConfirm() else null }
                if(credential==null) { LanWire.writeApproval(output,false);return@coroutineScope }
                val authorized=credential.use { it.copyForAuthenticatedTransport() }
                token=authorized
                check(!closed && link.current())
                invitationDeadline.cancel()
                sessionDeadline=launch { delay(15*60*1000L);close() }
                LanWire.writeApproval(output,true)
                withContext(Dispatchers.Main.immediate) { if(!closed) onConnected() }
                var window=SystemClock.elapsedRealtime()
                var requests=0
                while(!closed) {
                    currentCoroutineContext().ensureActive()
                    val request=LanWire.readRequest(input)
                    val now=SystemClock.elapsedRealtime()
                    if(now-window>=1000) { window=now;requests=0 }
                    check(++requests<=8 && link.current() && !closed)
                    val status=withContext(Dispatchers.Main.immediate) {
                        check(!closed)
                        onRequest(authorized,request)
                    }
                    LanWire.writeStatus(output,status)
                    if(status.decision in setOf(RemoteDecision.NO_SESSION,RemoteDecision.EXPIRED,RemoteDecision.UNAUTHORIZED,RemoteDecision.REPLAY)) break
                }
            } finally {
                invitationDeadline.cancel();sessionDeadline?.cancel()
                close();token?.fill(0);invitation?.close();identity?.close()
            }
        }
    }
}

internal class RemoteClientTransport: RemoteLease() {
    private val actions=Channel<RemoteAction>(capacity=1)
    fun send(action: RemoteAction): Boolean = !closed && action!=RemoteAction.STATUS && actions.trySend(action).isSuccess
    override fun close() { actions.close();super.close() }
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun run(context: Context,invitation: LanInvitation,onWaiting: ()->Unit,onConnected: ()->Unit,
        onStatus: (LanRequest,LanStatus)->Unit) = withContext(Dispatchers.IO) {
        coroutineScope {
            val setupDeadline=launch { delay(45_000);close() }
            var sessionDeadline: Job?=null
            try {
                val link=WifiLan.find(context)
                val address=InetAddress.getByAddress(invitation.address())
                check(link.accepts(address) && link.current())
                val raw=attach(link.network.socketFactory.createSocket())
                raw.connect(InetSocketAddress(address,invitation.port),5000)
                raw.soTimeout=5000
                val fingerprint=invitation.fingerprint()
                val tls=try { RemoteTls.client(fingerprint) } finally { fingerprint.fill(0) }
                val socket=attach(tls.socketFactory.createSocket(raw,address.hostAddress,invitation.port,true) as SSLSocket)
                RemoteTls.configure(socket)
                socket.soTimeout=5000
                socket.startHandshake() // verify exact invitation fingerprint BEFORE sending proof
                val proof=invitation.proof()
                try { LanWire.writeProof(socket.outputStream,proof) } finally { proof.fill(0);invitation.close() }
                socket.soTimeout=30_000
                withContext(Dispatchers.Main.immediate) { if(!closed) onWaiting() }
                check(LanWire.readApproval(socket.inputStream))
                socket.soTimeout=5000
                setupDeadline.cancel()
                sessionDeadline=launch { delay(15*60*1000L);close() }
                withContext(Dispatchers.Main.immediate) { if(!closed) onConnected() }
                var sequence=0L
                while(!closed) {
                    currentCoroutineContext().ensureActive()
                    check(link.current())
                    // Atomic select avoids dropping a button press at the heartbeat timeout boundary.
                    val action=select<RemoteAction> {
                        actions.onReceiveCatching { it.getOrNull() ?: RemoteAction.STATUS }
                        onTimeout(1000) { RemoteAction.STATUS }
                    }
                    if(closed) break
                    val request=LanRequest(++sequence,action)
                    LanWire.writeRequest(socket.outputStream,request)
                    val status=LanWire.readStatus(socket.inputStream)
                    withContext(Dispatchers.Main.immediate) { if(!closed) onStatus(request,status) }
                    if(status.decision in setOf(RemoteDecision.NO_SESSION,RemoteDecision.EXPIRED,RemoteDecision.UNAUTHORIZED,RemoteDecision.REPLAY)) break
                }
            } finally {
                setupDeadline.cancel();sessionDeadline?.cancel()
                close();invitation.close()
            }
        }
    }
}
