package pe.ruletea.app

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.AdminPin
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PinStoreInstrumentedTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="pin-test-"+UUID.randomUUID()
    private val alias="pe.ruletea.test."+name
    private val prefs get()=context.getSharedPreferences(name,Context.MODE_PRIVATE)
    private fun store()=PinStore(context,name,alias)
    private fun removeKey()=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
    @After fun clean() { context.deleteSharedPreferences(name);removeKey() }

    @Test fun migrationPreservesPinAndRemovesLegacyVerifier() {
        val salt=AdminPin.newSalt()
        val hash=AdminPin.derive("123456",salt)
        assertTrue(prefs.edit().putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP))
            .putString("hash",Base64.encodeToString(hash,Base64.NO_WRAP)).putInt("failures",2).commit())
        val store=store()
        assertTrue(store.initialize())
        assertTrue(store.configured())
        assertFalse(prefs.contains("salt"))
        assertFalse(prefs.contains("hash"))
        assertFalse(prefs.contains("failures"))
        val before=prefs.getString("pin_ciphertext_v1","")
        assertNotNull(before)
        assertTrue(store.verify("123456"))
        assertNotEquals(before,prefs.getString("pin_ciphertext_v1",""))
        assertTrue(store.change("123456","654321"))
        val reopened=store()
        assertTrue(reopened.initialize())
        assertFalse(reopened.verify("123456"))
        assertTrue(reopened.verify("654321"))
    }

    @Test fun lockoutSurvivesNewInstance() {
        val store=store()
        assertTrue(store.initialize())
        assertTrue(store.create("123456"))
        repeat(5) { assertFalse(store.verify("654321")) }
        val reopened=store()
        assertTrue(reopened.initialize())
        assertTrue(reopened.remainingSeconds()>0)
        assertFalse(reopened.verify("123456"))
    }

    @Test fun missingKeyDoesNotPermitReset() {
        val store=store()
        assertTrue(store.initialize())
        assertTrue(store.create("123456"))
        removeKey()
        val reopened=store()
        assertFalse(reopened.initialize())
        assertTrue(reopened.configured())
        assertFalse(reopened.create("654321"))
        assertFalse(reopened.verify("123456"))
        assertTrue(prefs.contains("pin_ciphertext_v1"))
    }

    @Test fun missingCiphertextWithExistingKeyDoesNotPermitReset() {
        val store=store()
        assertTrue(store.initialize())
        assertTrue(store.create("123456"))
        assertTrue(prefs.edit().remove("pin_ciphertext_v1").commit())
        val reopened=store()
        assertFalse(reopened.initialize())
        assertTrue(reopened.configured())
        assertFalse(reopened.create("654321"))
        assertFalse(reopened.verify("123456"))
    }

    @Test fun tamperedCiphertextFailsClosed() {
        val store=store()
        assertTrue(store.initialize())
        assertTrue(store.create("123456"))
        val data=Base64.decode(prefs.getString("pin_ciphertext_v1",""),Base64.NO_WRAP)
        data[data.lastIndex]=(data.last().toInt() xor 1).toByte()
        assertTrue(prefs.edit().putString("pin_ciphertext_v1",Base64.encodeToString(data,Base64.NO_WRAP)).commit())
        val reopened=store()
        assertFalse(reopened.initialize())
        assertFalse(reopened.create("654321"))
    }
    @Test fun monotonicDeadlineSurvivesProcessAndRebootAndEscalates() {
        var now=1000L
        var boot=10
        fun fake()=PinStore(context,name,alias,{now},{boot})
        val first=fake()
        assertTrue(first.initialize());assertTrue(first.create("123456"))
        repeat(5) { assertFalse(first.verify("654321")) }
        assertEquals(60L,first.remainingSeconds())
        now+=30_000
        val reopened=fake();assertTrue(reopened.initialize())
        assertEquals(30L,reopened.remainingSeconds())
        assertFalse(reopened.verify("123456"))
        boot++;now=100
        val restarted=fake();assertTrue(restarted.initialize())
        assertEquals(60L,restarted.remainingSeconds())
        now+=60_000
        repeat(5) { assertFalse(restarted.verify("654321")) }
        assertEquals(120L,restarted.remainingSeconds())
        now+=120_000
        assertTrue(restarted.verify("123456"))
        repeat(5) { assertFalse(restarted.verify("654321")) }
        assertEquals(60L,restarted.remainingSeconds())
    }
    @Test fun encryptedV1MigratesWithSameKeyAndConservativeLock() {
        var now=500L
        fun fake()=PinStore(context,name,alias,{now},{9})
        val first=fake();assertTrue(first.initialize());assertTrue(first.create("123456"))
        val salt=AdminPin.newSalt()
        val hash=AdminPin.derive("123456",salt)
        val clear=java.nio.ByteBuffer.allocate(60).put(salt).put(hash).putInt(0).putLong(1L).array()
        try {
            val key=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(alias,null) as javax.crypto.SecretKey
            val cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,key)
            cipher.updateAAD("pe.ruletea.pin.v1".toByteArray(Charsets.UTF_8))
            val legacy=Base64.encodeToString(byteArrayOf(1)+cipher.iv+cipher.doFinal(clear),Base64.NO_WRAP)
            assertTrue(prefs.edit().putString("pin_ciphertext_v1",legacy).commit())
            val migrated=fake();assertTrue(migrated.initialize())
            assertEquals(60L,migrated.remainingSeconds())
            assertEquals(2,Base64.decode(prefs.getString("pin_ciphertext_v1",""),Base64.NO_WRAP)[0].toInt())
            assertFalse(migrated.verify("123456"))
            now+=60_000
            assertTrue(migrated.verify("123456"))
        } finally { clear.fill(0);salt.fill(0);hash.fill(0) }
    }
}
