package pe.ruletea.engine

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.*

class LanProtocolTest {
    @Test fun invitationRoundTripRequiresPrivateAddressAndExactCanonicalCode() {
        val ip=byteArrayOf(192.toByte(),168.toByte(),1,8)
        val cert=ByteArray(32){it.toByte()}
        val invite=LanInvitation.create(ip,49152,cert)
        try {
            assertEquals("LanInvitation(redacted)",invite.toString())
            val code=invite.code()
            val parsed=LanInvitation.parse(code)
            try {
                assertContentEquals(ip,parsed.address())
                assertContentEquals(cert,parsed.fingerprint())
                assertEquals(49152,parsed.port)
                assertTrue(invite.matchesProof(parsed.proof()))
                assertFalse(invite.matchesProof(ByteArray(31)))
                assertFalse(invite.matchesProof(parsed.proof().also { it[0]=(it[0].toInt() xor 1).toByte() }))
                assertEquals(code,parsed.code())
                assertFails { LanInvitation.parse(code+"=") }
                assertFails { LanInvitation.parse(code.dropLast(1)) }
                assertFails { LanInvitation.parse(code.replaceFirst("RT1-","RT2-")) }
            } finally { parsed.close() }
            assertFalse(parsed.matchesProof(ByteArray(32)))
            assertFails { parsed.proof() }
            assertFails { parsed.code() }
            assertFails { LanInvitation.create(byteArrayOf(8,8,8,8),49152,cert) }
            assertFails { LanInvitation.create(ip,80,cert) }
            assertFails { LanInvitation.create(ip,49152,ByteArray(31)) }
        } finally { invite.close() }
        assertTrue(LanInvitation.isPrivateIpv4(byteArrayOf(10,1,2,3)))
        assertTrue(LanInvitation.isPrivateIpv4(byteArrayOf(172.toByte(),16,0,1)))
        assertFalse(LanInvitation.isPrivateIpv4(byteArrayOf(172.toByte(),32,0,1)))
        assertFalse(LanInvitation.isPrivateIpv4(byteArrayOf(127,0,0,1)))
        assertFalse(LanInvitation.isPrivateIpv4(ByteArray(16)))
    }
    @Test fun everyWireActionAndStateRoundTripsAndUnknownCodesFail() {
        fun encoded(write:(ByteArrayOutputStream)->Unit)=ByteArrayOutputStream().also(write).toByteArray()
        for(action in RemoteAction.entries) {
            val request=LanRequest(9,action)
            assertEquals(request,LanWire.readRequest(ByteArrayInputStream(encoded { LanWire.writeRequest(it,request) })))
        }
        val proof=ByteArray(32){it.toByte()}
        assertContentEquals(proof,LanWire.readProof(ByteArrayInputStream(encoded { LanWire.writeProof(it,proof) })))
        for(value in listOf(true,false)) assertEquals(value,LanWire.readApproval(ByteArrayInputStream(encoded { LanWire.writeApproval(it,value) })))
        for(decision in RemoteDecision.entries) for(flags in 0..15) {
            val state=HostControlState(flags and 1!=0,flags and 2!=0,flags and 4!=0,flags and 8!=0)
            val status=LanStatus(decision,state)
            assertEquals(status,LanWire.readStatus(ByteArrayInputStream(encoded { LanWire.writeStatus(it,status) })))
        }
        assertFails { LanWire.readRequest(ByteArrayInputStream(ByteArray(9))) }
        val bad=encoded { LanWire.writeRequest(it,LanRequest(1,RemoteAction.START)) }.also { it[8]=127 }
        assertFails { LanWire.readRequest(ByteArrayInputStream(bad)) }
        assertFails { LanWire.readStatus(ByteArrayInputStream(byteArrayOf(127,0))) }
        assertFails { LanWire.readStatus(ByteArrayInputStream(byteArrayOf(0,16))) }
        assertFails { LanWire.readApproval(ByteArrayInputStream(byteArrayOf(2))) }
        assertFails { LanWire.readProof(ByteArrayInputStream(ByteArray(36))) }
        assertFails { LanWire.readProof(ByteArrayInputStream(encoded { LanWire.writeProof(it,proof) }.dropLast(1).toByteArray())) }
        assertFails { LanWire.writeRequest(ByteArrayOutputStream(),LanRequest(0,RemoteAction.START)) }
        assertFails { LanWire.writeProof(ByteArrayOutputStream(),ByteArray(31)) }
    }
    @Test fun disconnectReleasesPauseAndMuteWithoutInterruptingRound() {
        val gate=RemoteSessionGate { 0L }
        val credential=gate.approve()
        val token=credential.copyForAuthenticatedTransport()
        gate.hostReady(true)
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,1,RemoteAction.START))
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,2,RemoteAction.PAUSE_STARTS))
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,3,RemoteAction.MUTE))
        val before=gate.state()
        assertEquals(RemoteDecision.ACCEPTED,gate.accept(token,4,RemoteAction.STATUS))
        assertEquals(before,gate.state())
        gate.hostReleaseRemote()
        assertEquals(HostControlState(ready=true,running=true),gate.state())
        assertEquals(RemoteDecision.NO_SESSION,gate.accept(token,5,RemoteAction.START))
        credential.close()
        assertContentEquals(ByteArray(32),credential.copyForAuthenticatedTransport())
    }
}
