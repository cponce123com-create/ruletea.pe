package pe.ruletea.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts each event independently, binding the ciphertext to its event ID. */
internal class EventOperationsVault(private val alias: String) {
    companion object {
        const val MAX_CHARS=512*1024
        private const val MAX_BYTES=MAX_CHARS*3
        private const val MAX_ENCODED=(MAX_BYTES+29+2)/3*4
    }
    fun hasKey(): Boolean=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(alias)
    private fun key(create: Boolean): SecretKey {
        val keys=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing=keys.getKey(alias,null)
        if(existing!=null) return existing as SecretKey
        check(create && !keys.containsAlias(alias)) { "OPS_KEY_UNAVAILABLE" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
    private fun aad(id: String)="pe.ruletea.operations.v2:"+id
    fun seal(id: String,raw: String,allowKeyCreation: Boolean): String {
        require(raw.length<=MAX_CHARS)
        val clear=raw.toByteArray(Charsets.UTF_8)
        try {
            require(clear.size<=MAX_BYTES)
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,key(allowKeyCreation))
            cipher.updateAAD(aad(id).toByteArray(Charsets.UTF_8))
            val encrypted=cipher.doFinal(clear)
            require(cipher.iv.size==12 && encrypted.size==clear.size+16)
            return Base64.encodeToString(byteArrayOf(2)+cipher.iv+encrypted,Base64.NO_WRAP)
        } finally { clear.fill(0) }
    }
    fun open(id: String,encoded: String): String {
        require(encoded.length in 40..MAX_ENCODED)
        val bytes=Base64.decode(encoded,Base64.NO_WRAP)
        require(bytes.size in 29..(MAX_BYTES+29) && bytes[0]==2.toByte())
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,bytes.copyOfRange(1,13)))
        cipher.updateAAD(aad(id).toByteArray(Charsets.UTF_8))
        val clear=cipher.doFinal(bytes,13,bytes.size-13)
        return try { String(clear,Charsets.UTF_8).also { require(it.length<=MAX_CHARS) } }
        finally { clear.fill(0) }
    }
}
