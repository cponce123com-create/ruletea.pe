package pe.ruletea.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Versioned authenticated record stream. No plaintext files, compression or unbounded reads. */
object BackupEnvelope {
    private val magic="RULETEA1".toByteArray(Charsets.US_ASCII)
    private const val ITERATIONS=600_000
    const val MAX_FRAMES=122
    const val MAX_FRAME=2*1024*1024
    const val MAX_TOTAL=34*1024*1024
    private const val HEADER_SIZE=36 // magic, 16-byte salt, 8-byte nonce prefix, record count
    private val random=SecureRandom()
    fun validPassword(value: CharArray)=value.size in 12..128 && value.any { !it.isWhitespace() }

    private fun key(password: CharArray,salt: ByteArray): ByteArray {
        require(validPassword(password))
        val spec=PBEKeySpec(password,salt,ITERATIONS,256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
    private fun cipher(mode: Int,key: ByteArray,header: ByteArray,index: Int,length: Int): Cipher {
        val nonce=ByteBuffer.allocate(12).put(header,24,8).putInt(index).array()
        val associated=ByteBuffer.allocate(HEADER_SIZE+8).put(header).putInt(index).putInt(length).array()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,nonce))
            updateAAD(associated)
        }
    }
    fun write(output: OutputStream,password: CharArray,frames: List<ByteArray>) {
        require(frames.size in 1..MAX_FRAMES && frames.all { it.size in 1..MAX_FRAME })
        require(frames.sumOf { it.size.toLong() }<=MAX_TOTAL)
        val salt=ByteArray(16).also(random::nextBytes)
        val prefix=ByteArray(8).also(random::nextBytes)
        val header=ByteBuffer.allocate(HEADER_SIZE).put(magic).put(salt).put(prefix).putInt(frames.size).array()
        val secret=key(password,salt)
        try {
            val data=DataOutputStream(output)
            data.write(header)
            frames.forEachIndexed { index,frame ->
                data.writeInt(frame.size)
                data.write(cipher(Cipher.ENCRYPT_MODE,secret,header,index,frame.size).doFinal(frame))
            }
            data.flush()
        } finally { secret.fill(0) }
    }
    fun read(input: InputStream,password: CharArray): List<ByteArray> {
        val data=DataInputStream(input)
        val header=ByteArray(HEADER_SIZE).also(data::readFully)
        require(header.copyOfRange(0,8).contentEquals(magic))
        val count=ByteBuffer.wrap(header,32,4).int
        require(count in 1..MAX_FRAMES)
        val secret=key(password,header.copyOfRange(8,24))
        val frames=ArrayList<ByteArray>(count)
        var total=0L
        try {
            repeat(count) { index ->
                val length=data.readInt()
                require(length in 1..MAX_FRAME)
                total+=length
                require(total<=MAX_TOTAL)
                val encrypted=ByteArray(length+16).also(data::readFully)
                frames.add(cipher(Cipher.DECRYPT_MODE,secret,header,index,length).doFinal(encrypted))
            }
            require(data.read()==-1) // reject append, truncation and reordering
            return frames
        } catch(e: Exception) {
            frames.forEach { it.fill(0) }
            throw e
        } finally { secret.fill(0) }
    }
}
