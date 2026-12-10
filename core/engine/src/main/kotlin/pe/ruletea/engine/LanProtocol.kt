package pe.ruletea.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** V1 direct local pairing. The entire code must be exchanged privately and physically.
 * The certificate fingerprint is an out-of-band trust anchor, not a trust-all certificate policy.
 */
class LanInvitation private constructor(private val ip: ByteArray,val port: Int,
    private val certificate: ByteArray,private val secret: ByteArray): AutoCloseable {
    companion object {
        private const val PREFIX="RT1-"
        private const val SIZE=70
        private val random=SecureRandom()
        fun isPrivateIpv4(ip: ByteArray): Boolean {
            if(ip.size!=4) return false
            val a=ip[0].toInt() and 255
            val b=ip[1].toInt() and 255
            return a==10 || (a==172 && b in 16..31) || (a==192 && b==168)
        }
        fun create(ip: ByteArray,port: Int,certificate: ByteArray): LanInvitation {
            require(isPrivateIpv4(ip) && port in 1024..65535 && certificate.size==32)
            return LanInvitation(ip.copyOf(),port,certificate.copyOf(),ByteArray(32).also(random::nextBytes))
        }
        fun parse(text: String): LanInvitation {
            val value=text.trim()
            require(value.length==PREFIX.length+94 && value.startsWith(PREFIX))
            val raw=Base64.getUrlDecoder().decode(value.substring(PREFIX.length))
            try {
                require(raw.size==SIZE)
                require(Base64.getUrlEncoder().withoutPadding().encodeToString(raw)==value.substring(PREFIX.length))
                val input=ByteBuffer.wrap(raw)
                val ip=ByteArray(4).also(input::get)
                val port=input.short.toInt() and 65535
                require(isPrivateIpv4(ip) && port in 1024..65535)
                return LanInvitation(ip,port,ByteArray(32).also(input::get),ByteArray(32).also(input::get))
            } finally { raw.fill(0) }
        }
    }
    @Volatile private var closed=false
    fun address()=ip.copyOf()
    fun fingerprint()=certificate.copyOf()
    @Synchronized fun proof(): ByteArray { check(!closed);return secret.copyOf() }
    @Synchronized fun matchesProof(candidate: ByteArray)=!closed && candidate.size==32 && MessageDigest.isEqual(secret,candidate)
    @Synchronized fun code(): String {
        check(!closed)
        val raw=ByteBuffer.allocate(SIZE).put(ip).putShort(port.toShort()).put(certificate).put(secret).array()
        return try { PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(raw) }
        finally { raw.fill(0) }
    }
    @Synchronized override fun close() { closed=true;secret.fill(0);certificate.fill(0) }
    override fun toString()="LanInvitation(redacted)"
}

data class LanRequest(val sequence: Long,val action: RemoteAction)
data class LanStatus(val decision: RemoteDecision,val state: HostControlState)

/** Fixed-length messages inside an authenticated TLS channel. No arbitrary strings, JSON or objects. */
object LanWire {
    private const val MAGIC=0x52544C31 // RTL1
    fun writeProof(output: OutputStream,proof: ByteArray) {
        require(proof.size==32)
        DataOutputStream(output).apply { writeInt(MAGIC);write(proof);flush() }
    }
    fun readProof(input: InputStream): ByteArray {
        val data=DataInputStream(input)
        require(data.readInt()==MAGIC)
        return ByteArray(32).also(data::readFully)
    }
    fun writeApproval(output: OutputStream,accepted: Boolean) {
        DataOutputStream(output).apply { writeByte(if(accepted) 1 else 0);flush() }
    }
    fun readApproval(input: InputStream): Boolean {
        val value=DataInputStream(input).readUnsignedByte()
        require(value in 0..1)
        return value==1
    }
    fun writeRequest(output: OutputStream,request: LanRequest) {
        require(request.sequence>0)
        DataOutputStream(output).apply { writeLong(request.sequence);writeByte(request.action.ordinal);flush() }
    }
    fun readRequest(input: InputStream): LanRequest {
        val data=DataInputStream(input)
        val sequence=data.readLong()
        require(sequence>0)
        val action=RemoteAction.entries.getOrNull(data.readUnsignedByte()) ?: error("REMOTE_ACTION")
        return LanRequest(sequence,action)
    }
    fun writeStatus(output: OutputStream,status: LanStatus) {
        val s=status.state
        val flags=(if(s.ready) 1 else 0) or (if(s.running) 2 else 0) or (if(s.paused) 4 else 0) or (if(s.muted) 8 else 0)
        DataOutputStream(output).apply { writeByte(status.decision.ordinal);writeByte(flags);flush() }
    }
    fun readStatus(input: InputStream): LanStatus {
        val data=DataInputStream(input)
        val decision=RemoteDecision.entries.getOrNull(data.readUnsignedByte()) ?: error("REMOTE_DECISION")
        val flags=data.readUnsignedByte()
        require(flags in 0..15)
        return LanStatus(decision,HostControlState(flags and 1!=0,flags and 2!=0,flags and 4!=0,flags and 8!=0))
    }
}
