package pe.ruletea.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import pe.ruletea.engine.*

@RunWith(AndroidJUnit4::class)
class RemoteTlsTest {
    private fun exchange(wrongPin: Boolean) {
        RemoteTlsIdentity.create().use { identity ->
            val server=identity.context.serverSocketFactory.createServerSocket() as SSLServerSocket
            server.use {
                RemoteTls.configure(server)
                val loop=InetAddress.getLoopbackAddress()
                server.bind(InetSocketAddress(loop,0))
                server.soTimeout=5000
                val executor=Executors.newSingleThreadExecutor()
                val received=executor.submit<Boolean> {
                    runCatching {
                        (server.accept() as SSLSocket).use { socket ->
                            socket.soTimeout=5000
                            RemoteTls.configure(socket)
                            socket.startHandshake()
                            val proof=LanWire.readProof(socket.inputStream)
                            val valid=proof.contentEquals(ByteArray(32){7})
                            LanWire.writeApproval(socket.outputStream,valid)
                            if(valid) {
                                val request=LanWire.readRequest(socket.inputStream)
                                LanWire.writeStatus(socket.outputStream,LanStatus(RemoteDecision.ACCEPTED,HostControlState(ready=true,running=request.action==RemoteAction.START)))
                            }
                            valid
                        }
                    }.getOrDefault(false)
                }
                try {
                    val pin=identity.fingerprint.copyOf()
                    if(wrongPin) pin[0]=(pin[0].toInt() xor 1).toByte()
                    val client=RemoteTls.client(pin).socketFactory.createSocket() as SSLSocket
                    val success=runCatching {
                        client.use { socket ->
                            socket.connect(InetSocketAddress(loop,server.localPort),5000)
                            socket.soTimeout=5000
                            RemoteTls.configure(socket)
                            socket.startHandshake()
                            LanWire.writeProof(socket.outputStream,ByteArray(32){7})
                            check(LanWire.readApproval(socket.inputStream))
                            LanWire.writeRequest(socket.outputStream,LanRequest(1,RemoteAction.START))
                            check(LanWire.readStatus(socket.inputStream).state.running)
                        }
                    }.isSuccess
                    assertEquals(!wrongPin,success)
                    assertEquals(!wrongPin,received.get(10,TimeUnit.SECONDS))
                } finally { executor.shutdownNow() }
            }
        }
    }
    @Test fun pinnedTlsExchangeWorksWithRealKeystoreIdentity()=exchange(false)
    @Test fun mismatchedFingerprintRejectsConnectionBeforeProof()=exchange(true)
}
