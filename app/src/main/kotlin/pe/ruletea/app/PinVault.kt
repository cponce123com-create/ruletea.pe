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
    private fun aad(version: Int)="pe.ruletea.pin.v"+version
    private fun aadBytes(version: Int)=aad(version).toByteArray(Charsets.UTF_8)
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
        val clear=ByteBuffer.allocate(68).put(value.salt).put(value.hash).putInt(value.attempts.failures)
            .putLong(value.attempts.blockedUntil).putInt(value.attempts.level).putInt(value.attempts.boot).array()
        try {
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            // Provider creates a new random IV on every write.
            cipher.init(Cipher.ENCRYPT_MODE,key(allowKeyCreation))
            cipher.updateAAD(aadBytes(2))
            val encrypted=cipher.doFinal(clear)
            require(cipher.iv.size==12 && encrypted.size==84)
            return Base64.encodeToString(byteArrayOf(2)+cipher.iv+encrypted,Base64.NO_WRAP)
        } finally { clear.fill(0) }
    }

    fun open(encoded: String,boot: Int,now: Long): PinCredential {
        require(encoded.length<=256)
        val bytes=Base64.decode(encoded,Base64.NO_WRAP)
        require(bytes.isNotEmpty())
        val version=bytes[0].toInt()
        require((version==1 && bytes.size==89) || (version==2 && bytes.size==97))
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        // A missing/invalid key for an existing ciphertext must not create new credentials.
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,bytes.copyOfRange(1,13)))
        cipher.updateAAD(aadBytes(version))
        val clear=cipher.doFinal(bytes,13,bytes.size-13)
        try {
            require(clear.size==if(version==1) 60 else 68)
            val buffer=ByteBuffer.wrap(clear)
            val salt=ByteArray(16).also { buffer.get(it) }
            val hash=ByteArray(32).also { buffer.get(it) }
            val failures=buffer.int;val deadline=buffer.long
            val attempts=if(version==1) PinAttemptState.fromLegacy(failures,deadline,boot,now)
                else PinAttemptState(failures,deadline,buffer.int,buffer.int).forBoot(boot,now)
            return PinCredential(salt,hash,attempts)
        } finally { clear.fill(0) }
    }
}
