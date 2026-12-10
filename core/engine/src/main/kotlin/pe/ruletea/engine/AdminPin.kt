package pe.ruletea.engine

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object AdminPin {
    private const val ITERATIONS = 210_000
    fun valid(pin: String): Boolean = pin.length in 6..10 && pin.all { it in '0'..'9' }
    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }
    fun derive(pin: String, salt: ByteArray): ByteArray {
        require(valid(pin) && salt.size == 16)
        val spec=PBEKeySpec(pin.toCharArray(),salt,ITERATIONS,256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
    fun matches(pin: String, salt: ByteArray, expected: ByteArray): Boolean =
        valid(pin) && salt.size==16 && expected.size==32 && MessageDigest.isEqual(derive(pin,salt),expected)
}
