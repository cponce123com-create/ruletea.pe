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
    @Test fun versionsOneThroughThreeRemainReadableAndPhaseOneFieldsRoundTrip() {
        val store=operations()
        val original=EventOperations("e",gifts=listOf(EventGift("g","Regalo",3)),participants=listOf(FreeParticipant("p","Ana")))
        for(version in 1..3) {
            val json=org.json.JSONObject(store.encode(original)).put("version",version)
            json.remove("excludeWinners")
            val gift=json.getJSONArray("gifts").getJSONObject(0)
            gift.remove("retired");gift.remove("previousLabels")
            json.getJSONArray("participants").getJSONObject(0).remove("retired")
            if(version==1) json.remove("winners")
            if(version<3) { json.remove("drawMode");json.remove("fixedPrize") }
            assertEquals(original,store.decode("e",json.toString()))
        }
        store.apply("e",EventCommand.AddGift(original.gifts.single()),emptyList())
        store.apply("e",EventCommand.Register(original.participants.single()),emptyList())
        store.apply("e",EventCommand.EditGift("g","Canasta",4),emptyList())
        store.apply("e",EventCommand.SetGiftRetired("g",true),emptyList())
        store.apply("e",EventCommand.EditParticipant("p","Ana María"),emptyList())
        store.apply("e",EventCommand.SetParticipantRetired("p",true),emptyList())
        store.apply("e",EventCommand.SetDrawRules(DrawRules(excludeWinners=false)),emptyList())
        val restored=operations().read("e")
        assertEquals(FreeParticipant("p","Ana María",true),restored.participants.single())
        assertEquals(EventGift("g","Canasta",4,retired=true,previousLabels=setOf("Regalo")),restored.gifts.single())
        assertFalse(restored.drawRules.excludeWinners)
        assertEquals(restored,store.decode("e",store.encode(restored)))
        assertFalse(checkNotNull(prefs.getString("eventOpsV2:e",null)).contains("Ana María"))
    }
    @Test fun batchPersistsInOneEncryptedRecordAndRejectedBatchDoesNotChangeIt() {
        val store=operations()
        val roster=listOf(FreeParticipant("a","Ana privada"),FreeParticipant("b","Luis privado"))
        val result=store.apply("e",EventCommand.RegisterBatch(roster),emptyList())
        assertTrue(result is OperationResult.Saved)
        val encrypted=checkNotNull(prefs.getString("eventOpsV2:e",null))
        assertFalse(encrypted.contains("Ana privada"))
        assertEquals(roster,operations().read("e").participants)
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),
            store.apply("e",EventCommand.RegisterBatch(listOf(FreeParticipant("c","Otra"),roster[0])),emptyList()))
        assertEquals(encrypted,prefs.getString("eventOpsV2:e",null))
        assertEquals(roster,operations().read("e").participants)
    }
    @Test fun v4MigrationRetainsLegacyAwardsInEncryptedV5Record() {
        val store=operations()
        val id="legacy-event"
        val gift=EventGift("gift","Premio",1)
        val original=EventOperations(id,gifts=listOf(gift))
        val json=org.json.JSONObject(store.encode(original)).put("version",4)
        json.remove("legacyAwards")
        val encrypted=EventOperationsVault(alias).seal(id,json.toString(),true)
        assertTrue(prefs.edit().putString("eventOpsV2:"+id,encrypted).commit())
        val row=RoundRecord("Evento","Premio",1,id,"old")
        val migrated=store.reconcile(id,listOf(row))
        assertEquals(listOf(row),migrated.legacyAwards)
        assertEquals(0,migrated.stock(gift).availableForDraw)
        assertEquals(migrated,operations().read(id))
        assertEquals(migrated,store.reconcile(id,listOf(row)))
        val clear=EventOperationsVault(alias).open(id,checkNotNull(prefs.getString("eventOpsV2:"+id,null)))
        assertEquals(5,org.json.JSONObject(clear).getInt("version"))
    }
    @Test fun verifiedReadsAreScopedAndRecheckTheEnvelopeOnChange() {
        val store=operations()
        store.apply("e",EventCommand.Register(FreeParticipant("p","Ana")),emptyList())
        lateinit var first: EventOperations
        store.withVerifiedReads {
            first=store.read("e")
            assertSame(first,store.read("e"))
            store.withVerifiedReads { assertSame(first,store.read("e")) }
            store.apply("e",EventCommand.EditParticipant("p","Ana nueva"),emptyList())
            val changed=store.read("e")
            assertNotSame(first,changed)
            assertEquals("Ana nueva",changed.participants.single().alias)
            assertSame(changed,store.read("e"))
            val key="eventOpsV2:e"
            val saved=checkNotNull(prefs.getString(key,null))
            assertTrue(prefs.edit().putString(key,"corrupt").commit())
            assertTrue(runCatching { store.read("e") }.isFailure)
            assertTrue(prefs.edit().putString(key,saved).commit())
        }
        val fresh=store.read("e")
        assertNotSame(fresh,store.read("e"))
        assertEquals("Ana nueva",fresh.participants.single().alias)
        val aborted=runCatching { store.withVerifiedReads { store.read("e");error("test") } }
        assertTrue(aborted.isFailure)
        KeyStore.getInstance("AndroidKeyStore").apply { load(null);deleteEntry(alias) }
        // New operations must authenticate again, not use a process-long plaintext cache.
        assertTrue(runCatching { store.withVerifiedReads { store.read("e") } }.isFailure)
    }
    @Test fun scopedLibraryAndLedgerReadsInvalidateOnWriteAndNeverBypassGate() {
        val gate=StorageWriteGate()
        val show=ShowStore(prefs,gate)
        val initial=show.library()
        show.withSnapshots {
            val library=show.library()
            assertSame(library,show.library())
            val row=RoundRecord(initial.active.wheel.title,initial.active.wheel.segments.first().label,1,initial.activeId,"round")
            val before=show.journalSnapshot()
            assertSame(before,show.journalSnapshot())
            assertTrue(show.beginRound(row))
            val pending=show.journalSnapshot()
            assertNotSame(before,pending)
            assertEquals(RoundStatus.PENDING,pending.pending?.status)
            assertTrue(show.finishRound(row.roundId))
            val complete=show.journalSnapshot()
            assertNotSame(pending,complete)
            assertEquals(row,complete.history.single())
            val updated=initial.copy(events=listOf(initial.active.copy(wheel=initial.active.wheel.copy(title="Cambio"))))
            assertTrue(show.confirmLibrary(updated))
            assertEquals(updated,show.library())
            assertNotSame(library,show.library())
            gate.block()
            assertTrue(runCatching { show.library() }.isFailure)
            assertTrue(runCatching { show.journalSnapshot() }.isFailure)
        }
    }
}
