package pe.ruletea.app

import org.json.JSONArray
import org.json.JSONObject
import pe.ruletea.engine.*
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal data class RestoredEvent(val library: EventLibrary,val history: List<ResultEntry>,val operations: EventOperations,val discardedCount: Int=0)
internal data class ArchivedEvent(val library: EventLibrary,val history: List<ResultEntry>,val operations: EventOperations,val archivedTitle: String)
internal data class RestoreHistoryReview(val eventId: String,val metadataDigest: String,val merge: RestoreHistoryMerge)
internal class BackupReviewRequired(val review: RestoreHistoryReview): IllegalStateException("BACKUP_REVIEW_REQUIRED")
internal class BackupConflict: IllegalArgumentException("BACKUP_CONFLICT")
internal class BackupWriteUnconfirmed: IllegalStateException("BACKUP_WRITE_UNCONFIRMED")

/** Portable single-event snapshot. Validate authenticated records before changing any live data. */
internal class EventBackup(private val show: ShowStore,private val ops: EventOperationsStore,private val assets: ImageAssets) {
    private fun references(event: ShowSettings,value: EventOperations)=
        (event.wheel.segments.mapNotNull { it.imageId }+value.referencedImages()).toSortedSet()

    private fun validId(value: String)=value.length in 1..128 && value.none { it.isWhitespace() || it.isISOControl() }

    private fun validate(event: ShowSettings,value: EventOperations,history: List<ResultEntry>) {
        require(validId(event.id) && event.id==value.eventId)
        RoundLedger(history)
        require(history.all { it.eventId==event.id && it.time>=0 && it.event.length in 1..80 &&
            it.label.length in 1..40 && (it.roundId.isEmpty() || validId(it.roundId)) })
        val rounds=history.filter { it.roundId.isNotEmpty() }.associateBy { it.roundId }
        value.legacyAwards.filter { it.roundId.isNotBlank() }.forEach { row -> rounds[row.roundId]?.let { require(it==row) } }
        value.winners.forEach { winner ->
            require(winner.round.status!=RoundStatus.PENDING)
            rounds[winner.round.roundId]?.let { require(it==winner.round) }
        }
        value.deliveries.forEach { delivery ->
            rounds[delivery.roundId]?.let { record ->
                val archived=value.winners.firstOrNull { it.round.roundId==record.roundId }
                val prize=if(archived==null) record.label else archived.prizeLabel
                require(record.status==RoundStatus.REVEALED && prize==delivery.resultLabel)
            }
        }
    }

    fun write(output: OutputStream,expected: EventLibrary,password: CharArray) {
        check(show.library()==expected)
        val event=expected.active
        val history=show.backupHistory().filter { it.eventId==event.id }
        val value=ops.read(event.id).reconcileLegacyAwards(history)
        validate(event,value,history)
        val ids=references(event,value)
        val rows=JSONArray().apply { history.forEach { put(show.encodeResult(it)) } }
        val metadata=JSONObject().put("format","ruletea-event-backup").put("version",1)
            .put("event",show.encode(event)).put("operations",JSONObject(ops.encode(value)))
            .put("history",rows).put("images",JSONArray(ids.toList())).toString().toByteArray(Charsets.UTF_8)
        val frames=mutableListOf(metadata)
        try {
            require(metadata.size in 1..BackupEnvelope.MAX_FRAME)
            var total=metadata.size.toLong()
            ids.forEach { id ->
                val bytes=assets.backupImage(id)
                frames.add(bytes);total+=bytes.size
                require(total<=BackupEnvelope.MAX_TOTAL)
            }
            BackupEnvelope.write(output,password,frames)
        } finally { frames.forEach { it.fill(0) } }
    }

    /**
     * Move only the active closed event. The caller supplies a NEW verified document publisher
     * and a fresh reader of that same document. Never remove local data on write/read/auth failure.
     * In production StudioRepository holds the shared transaction monitor throughout.
     */
    fun archive(expected: EventLibrary,password: CharArray,
        publish: ((OutputStream)->Unit)->Unit,read: ()->InputStream): ArchivedEvent {
        check(show.library()==expected && show.readDraft(expected)==null)
        val event=expected.active
        val history=show.backupHistory()
        val eventHistory=history.filter { it.eventId==event.id }
        val value=ops.read(event.id).reconcileLegacyAwards(eventHistory)
        check(value.closed)
        validate(event,value,eventHistory)
        publish { output -> write(output,expected,password) }
        // Authenticate the actual exported file, then compare its complete snapshot and images.
        val frames=read().use { BackupEnvelope.read(it,password) }
        try {
            val root=JSONObject(String(frames.first(),Charsets.UTF_8))
            require(root.getString("format")=="ruletea-event-backup" && root.getInt("version")==1)
            require(show.decode(root.getJSONObject("event"))==event)
            require(ops.decode(event.id,root.getJSONObject("operations").toString())==value)
            val rows=root.getJSONArray("history")
            require(rows.length()==eventHistory.size)
            require(List(rows.length()) { show.decodeResult(rows.getJSONObject(it)) }==eventHistory)
            val ids=references(event,value).toList()
            val images=root.getJSONArray("images")
            require(images.length()==ids.size && frames.size==ids.size+1)
            ids.forEachIndexed { index,id ->
                require(images.getString(index)==id)
                val original=assets.backupImage(id)
                try { require(MessageDigest.isEqual(original,frames[index+1])) }
                finally { original.fill(0) }
            }
            check(show.library()==expected && show.backupHistory()==history && show.readDraft(expected)==null)
            check(ops.read(event.id).reconcileLegacyAwards(eventHistory)==value)
            val remaining=expected.events.filter { it.id!=event.id }.ifEmpty { listOf(ShowStore.newEvent()) }
            val next=EventLibrary(remaining,remaining.first().id)
            val retained=history.filterNot { it.eventId==event.id }
            val active=ops.read(next.activeId)
            val saved=show.restoreEvent(expected,next,retained) { editor -> ops.stageArchived(editor,event.id) }
            if(!saved) { ops.markUnconfirmed();throw BackupWriteUnconfirmed() }
            // Files remain untouched; explicit cleanup may remove unreferenced thumbnails later.
            return ArchivedEvent(next,retained,active,event.wheel.title)
        } finally { frames.forEach { it.fill(0) } }
    }

    fun restore(input: InputStream,expected: EventLibrary,password: CharArray,approval: RestoreHistoryReview?=null): RestoredEvent {
        check(show.library()==expected)
        val frames=BackupEnvelope.read(input,password)
        try {
            val root=JSONObject(String(frames.first(),Charsets.UTF_8))
            require(root.getString("format")=="ruletea-event-backup" && root.getInt("version")==1)
            val event=show.decode(root.getJSONObject("event"))
            val decoded=ops.decode(event.id,root.getJSONObject("operations").toString())
            val rows=root.getJSONArray("history")
            require(rows.length()<=RoundLedger.LIMIT)
            val history=List(rows.length()) { show.decodeResult(rows.getJSONObject(it)) }
            val operations=decoded.reconcileLegacyAwards(history)
            validate(event,operations,history)
            val idsJson=root.getJSONArray("images")
            require(idsJson.length()==frames.size-1)
            val ids=List(idsJson.length()) { idsJson.getString(it) }
            require(ids.all(AssetRules::validId) && ids==references(event,operations).toList())
            val existing=show.backupHistory()
            val currentOps=expected.events.map { ops.read(it.id) }
            val pristine=show.pristine(expected) && currentOps.none { it.hasData }
            // Preserve IDs to make a repeat import detectable. No replacement of an actual event.
            if(!pristine && (expected.events.any { it.id==event.id } || existing.any { it.eventId==event.id })) throw BackupConflict()
            if(!pristine && expected.events.size>=EventLimits.MAX_EVENTS) throw BackupConflict()
            val importedIds=(history.map { it.roundId }.filter { it.isNotBlank() }+operations.deliveries.map { it.roundId }+operations.winners.map { it.round.roundId }+operations.legacyAwards.map { it.roundId }.filter { it.isNotBlank() }).toSet()
            val occupied=(existing.map { it.roundId }.filter { it.isNotBlank() }+currentOps.flatMap { value -> value.deliveries.map { it.roundId }+value.winners.map { it.round.roundId }+value.legacyAwards.map { it.roundId }.filter { it.isNotBlank() } }).toSet()
            if(importedIds.any { it in occupied }) throw BackupConflict()
            val next=EventLibrary((if(pristine) emptyList() else expected.events)+event,event.id)
            val merge=RoundLedger.mergeForRestore(existing,history)
            val digest=MessageDigest.getInstance("SHA-256").digest(frames.first()).joinToString("") { "%02x".format(it.toInt() and 255) }
            val review=RestoreHistoryReview(event.id,digest,merge)
            // No images or preferences are changed before explicit approval of the exact loss plan.
            if(merge.discarded.isNotEmpty() && approval!=review) throw BackupReviewRequired(review)
            if(approval!=null && approval!=review) throw BackupConflict()
            val merged=merge.retained
            // The encrypted archive is authenticated in full. Files are content-addressed and never overwrite.
            assets.restoreImages(ids.zip(frames.drop(1)).toMap())
            val saved=show.restoreEvent(expected,next,merged) { editor ->
                if(!pristine) currentOps.forEach { ops.stageReconciled(editor,it,existing) }
                ops.stageRestored(editor,operations,pristine)
            }
            if(!saved) { ops.markUnconfirmed();throw BackupWriteUnconfirmed() }
            return RestoredEvent(next,merged,operations,merge.discarded.size)
        } finally { frames.forEach { it.fill(0) } }
    }
}
