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
}
