package pe.ruletea.app

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class EventBackupTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val root=File(context.cacheDir,"backup-test-"+UUID.randomUUID()).apply { mkdirs() }
    private val password="frase de prueba segura".toCharArray()
    private val names=mutableListOf<String>()
    private data class Storage(val show: ShowStore,val ops: EventOperationsStore,val images: ImageAssets) {
        val backup get()=EventBackup(show,ops,images)
    }
    private fun storage(gate: StorageWriteGate=StorageWriteGate()): Storage {
        val name="backup-test-"+UUID.randomUUID()
        names.add(name)
        val prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE)
        return Storage(ShowStore(prefs,gate),EventOperationsStore(prefs,EventOperationsVault("pe.ruletea.test."+name),gate),ImageAssets(context,File(root,name)))
    }
    @After fun clean() {
        password.fill(0.toChar())
        val keys=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        names.forEach { name->context.deleteSharedPreferences(name);keys.deleteEntry("pe.ruletea.test."+name) }
        root.deleteRecursively()
    }
    private fun image(): Pair<String,ByteArray> {
        val bitmap=Bitmap.createBitmap(24,24,Bitmap.Config.ARGB_8888)
        val bytes=try {
            bitmap.eraseColor(android.graphics.Color.RED)
            ByteArrayOutputStream().also { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }.toByteArray()
        } finally { bitmap.recycle() }
        val id=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it.toInt() and 255)}
        return id to bytes
    }
    @Test fun fullEventRestoresOnDifferentKeyAndDuplicateIsRejected() {
        val from=storage()
        val original=from.show.library()
        val (id,photo)=image()
        from.images.restoreImages(mapOf(id to photo))
        val event=original.active.copy(wheel=original.active.wheel.copy(segments=original.active.wheel.segments.mapIndexed { index,slot ->
            if(index==0) slot.copy(imageId=id) else slot
        }))
        val library=EventLibrary(listOf(event),event.id)
        assertTrue(from.show.confirmLibrary(library))
        val label=event.wheel.segments.first().label
        from.ops.apply(event.id,EventCommand.AddGift(EventGift("g",label,3,id)),emptyList())
        from.ops.apply(event.id,EventCommand.Register(FreeParticipant("p","Alias privado")),emptyList())
        val round=RoundRecord(event.wheel.title,label,10,event.id,"r")
        assertTrue(from.show.beginRound(round))
        assertTrue(from.show.finishRound("r"))
        from.ops.apply(event.id,EventCommand.Deliver("r","g","p",12),from.show.history())
        from.ops.apply(event.id,EventCommand.Branding(EventBranding("Organizador","","Hola",id)),emptyList())
        from.ops.apply(event.id,EventCommand.Close(20),emptyList())
        val encoded=ByteArrayOutputStream().also { from.backup.write(it,library,password) }.toByteArray()
        val to=storage()
        val before=to.show.library()
        val restored=to.backup.restore(ByteArrayInputStream(encoded),before,password)
        assertEquals(library,restored.library)
        assertEquals(from.show.history(),restored.history)
        assertEquals(from.ops.read(event.id),restored.operations)
        assertEquals(restored.operations,to.ops.read(event.id))
        assertTrue(restored.operations.closed)
        assertEquals(2,restored.operations.available(restored.operations.gifts.single()))
        assertArrayEquals(photo,to.images.backupImage(id))
        assertEquals(library,to.show.library())
        assertTrue(runCatching { to.backup.restore(ByteArrayInputStream(encoded),library,password) }.exceptionOrNull() is BackupConflict)
        assertEquals(restored.operations,to.ops.read(event.id))
    }
    @Test fun wrongPasswordAndTamperingLeaveDestinationUnchanged() {
        val from=storage()
        val original=from.show.library()
        val event=ShowStore.newEvent("Otra actividad")
        val library=EventLibrary(original.events+event,event.id)
        assertTrue(from.show.confirmLibrary(library))
        val encoded=ByteArrayOutputStream().also { from.backup.write(it,library,password) }.toByteArray()
        val to=storage()
        val before=to.show.library()
        assertTrue(runCatching { to.backup.restore(ByteArrayInputStream(encoded),before,"otra frase de prueba".toCharArray()) }.isFailure)
        encoded[encoded.lastIndex]=(encoded.last().toInt() xor 1).toByte()
        assertTrue(runCatching { to.backup.restore(ByteArrayInputStream(encoded),before,password) }.isFailure)
        assertEquals(before,to.show.library())
        assertFalse(to.ops.read(before.activeId).hasData)
        assertTrue(to.show.history().isEmpty())
    }
    @Test fun missingImageAndPendingRoundCannotProduceSuccessfulBackup() {
        val from=storage()
        val original=from.show.library()
        val event=original.active.copy(wheel=original.active.wheel.copy(segments=original.active.wheel.segments.mapIndexed { index,slot ->
            if(index==0) slot.copy(imageId="a".repeat(64)) else slot
        }))
        val library=EventLibrary(listOf(event),event.id)
        assertTrue(from.show.confirmLibrary(library))
        assertTrue(runCatching { from.backup.write(ByteArrayOutputStream(),library,password) }.isFailure)
        assertTrue(from.show.confirmLibrary(original))
        assertTrue(from.show.beginRound(RoundRecord(original.active.wheel.title,original.active.wheel.segments.first().label,10,original.activeId,"pending")))
        assertTrue(runCatching { from.backup.write(ByteArrayOutputStream(),original,password) }.isFailure)
    }
    @Test fun historyCapacityRequiresExactApprovalAndRetainsNewestRecords() {
        val from=storage()
        val start=from.show.library()
        val event=ShowStore.newEvent("Evento portable")
        val source=EventLibrary(start.events+event,event.id)
        assertTrue(from.show.confirmLibrary(source))
        val item=RoundRecord(event.wheel.title,event.wheel.segments.first().label,1000,event.id,"source-r")
        assertTrue(from.show.beginRound(item))
        assertTrue(from.show.finishRound(item.roundId))
        val encoded=ByteArrayOutputStream().also { from.backup.write(it,source,password) }.toByteArray()
        val to=storage()
        val before=to.show.library()
        val previous=List(RoundLedger.LIMIT) { i ->
            RoundRecord(before.active.wheel.title,before.active.wheel.segments.first().label,i.toLong(),before.activeId,"existing-"+i)
        }
        assertTrue(to.show.restoreEvent(before,before,previous) { })
        val review=(runCatching { to.backup.restore(ByteArrayInputStream(encoded),before,password) }.exceptionOrNull() as BackupReviewRequired).review
        assertEquals(listOf(previous.first()),review.merge.discarded)
        assertEquals(before,to.show.library())
        assertEquals(previous,to.show.history())
        assertFalse(to.ops.read(before.activeId).hasData)
        val wrong=review.copy(metadataDigest="wrong")
        assertTrue(runCatching { to.backup.restore(ByteArrayInputStream(encoded),before,password,wrong) }.exceptionOrNull() is BackupReviewRequired)
        assertEquals(previous,to.show.history())
        val restored=to.backup.restore(ByteArrayInputStream(encoded),before,password,review)
        assertEquals(1,restored.discardedCount)
        assertEquals(RoundLedger.LIMIT,restored.history.size)
        assertEquals(item,restored.history.first())
        assertEquals(review.merge.retained,to.show.history())
        assertEquals(event.id,restored.library.activeId)
        assertEquals(listOf(item),restored.operations.legacyAwards)
        assertEquals(previous.toSet(),to.ops.read(before.activeId).legacyAwards.toSet())
    }
    @Test fun closedArchiveMovesOnlySelectedEventAndRestoresEverything() {
        val store=storage()
        val base=store.show.library()
        val (id,photo)=image()
        store.images.restoreImages(mapOf(id to photo))
        val event=base.active.copy(wheel=base.active.wheel.copy(segments=base.active.wheel.segments.mapIndexed { i,slot ->
            if(i==0) slot.copy(imageId=id) else slot
        }))
        val other=ShowStore.newEvent("Otro evento")
        val library=EventLibrary(listOf(other,event),event.id)
        assertTrue(store.show.confirmLibrary(library))
        val label=event.wheel.segments.first().label
        val round=RoundRecord(event.wheel.title,label,10,event.id,"archive-round")
        val unrelated=RoundRecord(other.wheel.title,other.wheel.segments.first().label,20,other.id,"other-round")
        assertTrue(store.show.beginRound(round));assertTrue(store.show.finishRound(round.roundId))
        assertTrue(store.show.beginRound(unrelated));assertTrue(store.show.finishRound(unrelated.roundId))
        assertTrue(store.ops.apply(event.id,EventCommand.AddGift(EventGift("g",label,1,id)),store.show.history()) is OperationResult.Saved)
        assertTrue(store.ops.apply(event.id,EventCommand.Register(FreeParticipant("p","Alias privado")),store.show.history()) is OperationResult.Saved)
        assertTrue(store.ops.apply(event.id,EventCommand.Deliver(round.roundId,"g","p",30),store.show.history()) is OperationResult.Saved)
        assertTrue(store.ops.apply(event.id,EventCommand.Close(40),store.show.history()) is OperationResult.Saved)
        val before=store.ops.read(event.id)
        var encoded=ByteArray(0)
        val result=store.backup.archive(library,password,
            { produce -> encoded=ByteArrayOutputStream().also { produce(it) }.toByteArray() },
            { ByteArrayInputStream(encoded) })
        assertEquals(listOf(other),result.library.events)
        assertEquals(listOf(unrelated),result.history)
        assertEquals(result.library,store.show.library())
        assertFalse(store.ops.read(event.id).hasData)
        assertArrayEquals(photo,store.images.backupImage(id))
        val restored=store.backup.restore(ByteArrayInputStream(encoded),result.library,password)
        assertEquals(library,restored.library)
        assertEquals(before,restored.operations)
        assertEquals(listOf(unrelated,round),restored.history)
        assertArrayEquals(photo,store.images.backupImage(id))
    }
    @Test fun archiveRejectsOpenEventCorruptReadbackAndWrongSnapshotWithoutRemovingLocalData() {
        val store=storage()
        val library=store.show.library()
        val id=library.activeId
        var published=false
        assertTrue(runCatching { store.backup.archive(library,password,{published=true},{error("unused")}) }.isFailure)
        assertFalse(published)
        assertTrue(store.ops.apply(id,EventCommand.Close(1),emptyList()) is OperationResult.Saved)
        val original=store.ops.read(id)
        val unrelated=storage()
        val another=unrelated.show.library()
        // Same default event identity, but different operations: authentication alone is insufficient.
        val wrong=ByteArrayOutputStream().also { unrelated.backup.write(it,another,password) }.toByteArray()
        var encoded=ByteArray(0)
        val write: ((java.io.OutputStream)->Unit)->Unit={produce ->
            encoded=ByteArrayOutputStream().also { produce(it) }.toByteArray()
        }
        assertTrue(runCatching { store.backup.archive(library,password,write,{ByteArrayInputStream(wrong)}) }.isFailure)
        assertEquals(library,store.show.library());assertEquals(original,store.ops.read(id))
        assertTrue(runCatching { store.backup.archive(library,password,write,{
            ByteArrayInputStream(encoded.copyOf().apply { this[lastIndex]=(this[lastIndex].toInt() xor 1).toByte() })
        }) }.isFailure)
        assertEquals(library,store.show.library());assertEquals(original,store.ops.read(id))
        assertTrue(runCatching { store.backup.archive(library,password,{error("write failed")},{error("unused")}) }.isFailure)
        assertEquals(library,store.show.library())
        val result=store.backup.archive(library,password,write,{ByteArrayInputStream(encoded)})
        assertEquals(1,result.library.events.size)
        assertNotEquals(id,result.library.activeId)
        assertFalse(store.ops.read(id).hasData)
        assertEquals(original,store.backup.restore(ByteArrayInputStream(encoded),result.library,password).operations)
    }
    @Test fun unconfirmedLocalRemovalBlocksStorageButVerifiedArchiveRemainsRestorable() {
        var fail=false
        val gate=StorageWriteGate { editor -> if(fail) false else editor.commit() }
        val store=storage(gate)
        val library=store.show.library()
        assertTrue(store.ops.apply(library.activeId,EventCommand.Close(1),emptyList()) is OperationResult.Saved)
        val original=store.ops.read(library.activeId)
        var encoded=ByteArray(0)
        fail=true
        val error=runCatching { store.backup.archive(library,password,
            { produce -> encoded=ByteArrayOutputStream().also { produce(it) }.toByteArray() },
            { ByteArrayInputStream(encoded) }) }.exceptionOrNull()
        assertTrue(error is BackupWriteUnconfirmed)
        assertTrue(gate.unconfirmed)
        val independent=storage()
        assertEquals(original,independent.backup.restore(ByteArrayInputStream(encoded),independent.show.library(),password).operations)
    }
}
