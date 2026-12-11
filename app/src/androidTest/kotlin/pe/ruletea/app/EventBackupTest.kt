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
    private fun storage(): Storage {
        val name="backup-test-"+UUID.randomUUID()
        names.add(name)
        val prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE)
        return Storage(ShowStore(prefs),EventOperationsStore(prefs,EventOperationsVault("pe.ruletea.test."+name)),ImageAssets(context,File(root,name)))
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
}
