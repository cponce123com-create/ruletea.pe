package pe.ruletea.engine

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.*

class BackupEnvelopeTest {
    private val password="frase de prueba larga".toCharArray()
    private val frames=listOf("Configuración".toByteArray(),ByteArray(1024){it.toByte()})
    private fun encode(): ByteArray=ByteArrayOutputStream().also { BackupEnvelope.write(it,password,frames) }.toByteArray()
    private fun decode(bytes:ByteArray,pass:CharArray=password)=BackupEnvelope.read(ByteArrayInputStream(bytes),pass)
    @Test fun authenticatedRoundTripAndFreshNonces() {
        val first=encode()
        val second=encode()
        assertFalse(first.contentEquals(second))
        assertFalse(String(first,Charsets.ISO_8859_1).contains("Configuración"))
        val result=decode(first)
        assertEquals(frames.size,result.size)
        frames.zip(result).forEach { (a,b)->assertContentEquals(a,b) }
    }
    @Test fun wrongPasswordTamperingTruncationAndAppendingAreRejected() {
        val bytes=encode()
        assertFails { decode(bytes,"otra frase diferente".toCharArray()) }
        val corrupt=bytes.copyOf().also { it[it.lastIndex]=(it.last().toInt() xor 1).toByte() }
        assertFails { decode(corrupt) }
        assertFails { decode(bytes.copyOf(bytes.size-1)) }
        assertFails { decode(bytes+0.toByte()) }
        val count=bytes.copyOf().also { it[35]=1 }
        assertFails { decode(count) }
    }
    @Test fun invalidBoundsAreRejectedBeforeAllocatingFrames() {
        assertFalse(BackupEnvelope.validPassword("short".toCharArray()))
        assertFalse(BackupEnvelope.validPassword(CharArray(12){' '}))
        assertTrue(BackupEnvelope.validPassword(password))
        assertFails { BackupEnvelope.write(ByteArrayOutputStream(),password,emptyList()) }
        assertFails { BackupEnvelope.write(ByteArrayOutputStream(),password,listOf(ByteArray(BackupEnvelope.MAX_FRAME+1))) }
        assertFails { decode(ByteArray(36)) }
        val bytes=encode()
        val invalid=bytes.copyOf().also { it[36]=127 }
        assertFails { decode(invalid) }
    }
}
