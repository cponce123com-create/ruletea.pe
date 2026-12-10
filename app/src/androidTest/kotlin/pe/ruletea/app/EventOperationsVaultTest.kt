package pe.ruletea.app

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.*
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class EventOperationsVaultTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="ops-vault-"+UUID.randomUUID()
    private val alias="pe.ruletea.test."+name
    private val prefs get()=context.getSharedPreferences(name,Context.MODE_PRIVATE)
    private fun store()=EventOperationsStore(prefs,EventOperationsVault(alias))
    private fun keys()=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    @After fun clean(){ context.deleteSharedPreferences(name);keys().deleteEntry(alias) }

    @Test fun legacyMigrationPreservesRecordsAndRemovesPlaintext() {
        val raw="""{"version":1,"eventId":"event","gifts":[{"id":"g","label":"Regalo","quantity":2}],"participants":[{"id":"p","alias":"Alias privado"}],"deliveries":[{"round":"r","gift":"g","participant":"p","label":"Regalo","time":12}],"branding":{"organizer":"","sponsor":"","welcome":""},"closedAt":null}"""
        assertTrue(prefs.edit().putString("eventOpsV1:event",raw).commit())
        val migrated=store().read("event")
        assertEquals("Alias privado",migrated.participants.single().alias)
        assertEquals(1,migrated.available(migrated.gifts.single()))
        assertFalse(prefs.contains("eventOpsV1:event"))
        val encrypted=checkNotNull(prefs.getString("eventOpsV2:event",null))
        assertFalse(encrypted.contains("Alias privado"))
        assertEquals(migrated,store().read("event"))
        assertEquals(migrated.copy(closedAt=100),assertSaved(store().apply("event",EventCommand.Close(100),emptyList())))
        assertNotEquals(encrypted,prefs.getString("eventOpsV2:event",null))
    }
    private fun assertSaved(value: OperationResult)=(value as OperationResult.Saved).value
    @Test fun ciphertextIsBoundToEventAndTamperingDoesNotFallBack() {
        store().apply("first",EventCommand.Register(FreeParticipant("p","Alias")),emptyList())
        val encrypted=checkNotNull(prefs.getString("eventOpsV2:first",null))
        assertTrue(prefs.edit().putString("eventOpsV2:other",encrypted).commit())
        assertTrue(runCatching { store().read("other") }.isFailure)
        val bytes=Base64.decode(encrypted,Base64.NO_WRAP)
        bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte()
        val tampered=Base64.encodeToString(bytes,Base64.NO_WRAP)
        assertTrue(prefs.edit().putString("eventOpsV2:first",tampered).putString("eventOpsV1:first","{}").commit())
        assertTrue(runCatching { store().read("first") }.isFailure)
        assertEquals(tampered,prefs.getString("eventOpsV2:first",null))
    }
    @Test fun missingKeyDoesNotCreateReplacementForAnyEncryptedEvent() {
        store().apply("first",EventCommand.Register(FreeParticipant("p","Alias")),emptyList())
        val encrypted=prefs.getString("eventOpsV2:first",null)
        keys().deleteEntry(alias)
        assertTrue(runCatching { store().read("first") }.isFailure)
        assertTrue(runCatching { store().apply("new",EventCommand.Register(FreeParticipant("n","Nuevo")),emptyList()) }.isFailure)
        assertFalse(keys().containsAlias(alias))
        assertEquals(encrypted,prefs.getString("eventOpsV2:first",null))
    }
}
