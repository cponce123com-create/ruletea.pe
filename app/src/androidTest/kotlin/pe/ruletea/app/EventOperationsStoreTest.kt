package pe.ruletea.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.*
import java.util.UUID
import java.security.KeyStore

@RunWith(AndroidJUnit4::class)
class EventOperationsStoreTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val name="ops-"+UUID.randomUUID()
    private val prefs get()=context.getSharedPreferences(name,Context.MODE_PRIVATE)
    private val alias="pe.ruletea.test."+name+".ops"
    private fun operations()=EventOperationsStore(prefs,EventOperationsVault(alias))
    @After fun clean(){context.deleteSharedPreferences(name);KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)}
    @Test fun recordsSurviveReopenAndAreNotCopiedInConfigurationBackup() {
        val show=ShowStore(prefs)
        val library=show.library()
        val id=library.activeId
        val ops=operations()
        ops.apply(id,EventCommand.AddGift(EventGift("g","Regalo",2,"a".repeat(64))),emptyList())
        ops.apply(id,EventCommand.Register(FreeParticipant("p","Alias privado")),emptyList())
        val round=RoundRecord(library.active.wheel.title,"Regalo",1,id,"r")
        ops.apply(id,EventCommand.Deliver("r","g","p",2),listOf(round))
        ops.apply(id,EventCommand.Branding(EventBranding("Organizador","","Bienvenidos","b".repeat(64))),emptyList())
        assertFalse(prefs.contains("eventOpsV1:"+id))
        assertFalse(checkNotNull(prefs.getString("eventOpsV2:"+id,null)).contains("Alias privado"))
        val reopened=operations().read(id)
        assertEquals(1,reopened.deliveries.size)
        assertEquals(1,reopened.available(reopened.gifts.first()))
        assertEquals(2,reopened.referencedImages().size)
        val raw=show.exportConfiguration(library)
        assertFalse(raw.contains("Alias privado"))
        assertFalse(raw.contains("eventOps"))
        val imported=show.importConfiguration(raw,library).events.last()
        assertFalse(ops.read(imported.id).hasData)
        ops.apply(id,EventCommand.Close(5),emptyList())
        assertTrue(operations().read(id).closed)
    }
    @Test fun corruptedOperationsFailClosedWithoutReset() {
        assertTrue(prefs.edit().putString("eventOpsV1:e","broken").commit())
        val store=operations()
        assertTrue(runCatching { store.read("e") }.isFailure)
        assertTrue(runCatching { store.apply("e",EventCommand.Close(1),emptyList()) }.isFailure)
        assertEquals("broken",prefs.getString("eventOpsV1:e",null))
    }
}
