package pe.ruletea.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import pe.ruletea.engine.PinAttemptState
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Versioned, authenticated encrypted verifier. The AES key never leaves Android Keystore. */
internal data class PinCredential(val salt: ByteArray,val hash: ByteArray,val attempts: PinAttemptState) {
    init { require(salt.size==16 && hash.size==32) }
}

internal class PinVault(private val alias: String) {
    private val aad="pe.ruletea.pin.v1".toByteArray(Charsets.UTF_8)
    fun hasKey(): Boolean=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(alias)

    private fun key(create: Boolean): SecretKey {
        val keys=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val current=keys.getKey(alias,null)
        if(current!=null) return current as SecretKey
        check(create && !keys.containsAlias(alias)) { "PIN_KEY_UNAVAILABLE" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build())
        }.generateKey()
    }

    fun seal(value: PinCredential, allowKeyCreation: Boolean): String {
        val clear=ByteBuffer.allocate(60).put(value.salt).put(value.hash).putInt(value.attempts.failures)
            .putLong(value.attempts.blockedUntil).array()
        try {
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            // Provider creates a new random IV on every write.
            cipher.init(Cipher.ENCRYPT_MODE,key(allowKeyCreation))
            cipher.updateAAD(aad)
            val encrypted=cipher.doFinal(clear)
            require(cipher.iv.size==12 && encrypted.size==76)
            return Base64.encodeToString(byteArrayOf(1)+cipher.iv+encrypted,Base64.NO_WRAP)
        } finally { clear.fill(0) }
    }

    fun open(encoded: String): PinCredential {
        require(encoded.length<=256)
        val bytes=Base64.decode(encoded,Base64.NO_WRAP)
        require(bytes.size==89 && bytes[0]==1.toByte())
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        // A missing/invalid key for an existing ciphertext must not create new credentials.
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,bytes.copyOfRange(1,13)))
        cipher.updateAAD(aad)
        val clear=cipher.doFinal(bytes,13,bytes.size-13)
        try {
            require(clear.size==60)
            val buffer=ByteBuffer.wrap(clear)
            val salt=ByteArray(16).also { buffer.get(it) }
            val hash=ByteArray(32).also { buffer.get(it) }
            return PinCredential(salt,hash,PinAttemptState(buffer.int,buffer.long))
        } finally { clear.fill(0) }
    }
}
