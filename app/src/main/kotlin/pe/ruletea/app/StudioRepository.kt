package pe.ruletea.app

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.ruletea.engine.*
import java.time.Instant

internal data class StudioBoot(val library: EventLibrary,val history: List<ResultEntry>,val recovered: Boolean,val draft: EditorDraft?=null,val draftWarning: Boolean=false,val operations: EventOperations=EventOperations(library.activeId))
internal data class JournalUpdate(val ok: Boolean,val history: List<ResultEntry>,val operations: EventOperations?=null)
internal data class ImageTarget(val eventId: String,val index: Int,val previous: Segment)

/** Narrow port for the saved Studio state; allows deterministic failure tests. */
internal interface StudioDataSource {
    val pins: PinStore
    suspend fun initialize(): Result<StudioBoot>
    suspend fun save(library: EventLibrary): Boolean
    suspend fun begin(record: ResultEntry): Boolean
    suspend fun beginFor(record: ResultEntry,person: FreeParticipant?): Boolean = if(person==null) begin(record) else false
    suspend fun finish(id: String): JournalUpdate
    suspend fun recover(): JournalUpdate
    suspend fun importImage(uri: Uri,target: ImageTarget,library: EventLibrary): Result<EventLibrary>
    suspend fun cleanup(library: EventLibrary): Result<ImageAssets.Cleanup>
    suspend fun export(uri: Uri,data: List<ResultEntry>): Boolean
    suspend fun writeDraft(baseline: ShowSettings,draft: EditorDraft?): Boolean
    suspend fun exportConfiguration(uri: Uri,library: EventLibrary): Boolean
    suspend fun importConfiguration(uri: Uri,library: EventLibrary): Result<EventLibrary>
    suspend fun operations(eventId: String): Result<EventOperations>
    suspend fun eventCommand(eventId: String,command: EventCommand): Result<OperationResult>
    suspend fun eventPhoto(eventId: String,giftId: String?,uri: Uri): Result<OperationResult>
    suspend fun eventReport(uri: Uri,eventId: String): Boolean
    suspend fun exportSecureEvent(uri: Uri,library: EventLibrary,password: CharArray): Boolean
    suspend fun restoreSecureEvent(uri: Uri,library: EventLibrary,password: CharArray,approval: RestoreHistoryReview?=null): Result<RestoredEvent>
}

/** IO boundary for the Studio. No Activity, Compose state or user-facing exception messages. */
internal class StudioRepository(
    context: Context,
    preferenceName: String="wheel",
    pinPreferenceName: String="admin_access",
    pinAlias: String="pe.ruletea.admin.pin.v1"
): StudioDataSource {
    private val app=context.applicationContext
    private val preferences by lazy { app.getSharedPreferences(preferenceName,Context.MODE_PRIVATE) }
    private val store by lazy { ShowStore(preferences) }
    private val eventStore by lazy { EventOperationsStore(preferences,EventOperationsVault(pinAlias+".ops")) }
    private val storageLock=Any()
    override val pins=PinStore(app,pinPreferenceName,pinAlias)
    private val assets by lazy { ImageAssets(app) }
    private val portableBackup by lazy { EventBackup(store,eventStore,assets) }
    private var storageUnconfirmed=false

    private suspend fun <T> io(code: String,operation: ()->T): Result<T> = withContext(Dispatchers.IO) {
        try { Result.success(synchronized(storageLock) { check(!storageUnconfirmed);operation() }) }
        catch(e: CancellationException) { throw e }
        catch(e: Exception) {
            Log.w("RuleteaStudio",code)
            Result.failure(e)
        }
    }

    override suspend fun initialize(): Result<StudioBoot> = io("STUDIO_OPEN_FAILED") {
        check(pins.initialize())
        val library=store.library()
        // Eagerly migrate and authenticate every existing event before offering the administrator.
        library.events.forEach { eventStore.read(it.id) }
        val recovered=recoverRounds()
        val activeOperations=eventStore.read(library.activeId)
        val draft=runCatching { store.readDraft(library) }
        StudioBoot(library,store.history(),recovered,draft.getOrNull(),draft.isFailure,activeOperations)
    }
    /** Explicit user saves and stage launch require confirmation on disk, not just apply(). */
    override suspend fun save(library: EventLibrary): Boolean=io("LIBRARY_SAVE_FAILED") {
        val previous=store.library()
        // Closed records are historical snapshots, not editable configurations.
        for(old in previous.events) {
            val next=library.events.firstOrNull { it.id==old.id }
            val operations=eventStore.read(old.id)
            check(next!=null || !operations.hasData)
            check(!operations.closed || next==old)
        }
        check(store.confirmEditorSave(library))
        true
    }.getOrDefault(false)

    override suspend fun begin(record: ResultEntry): Boolean=beginFor(record,null)
    override suspend fun beginFor(record: ResultEntry,person: FreeParticipant?): Boolean=io("ROUND_BEGIN_FAILED") {
        val event=store.library().active
        val ops=eventStore.read(event.id)
        val plan=ops.drawPlan(event.wheel)
        if(event.id!=record.eventId || record.roundId.isBlank() || record.time<0 || plan==null ||
            plan.options.none { it.recordLabel==record.label } || !ops.canCapture(record.roundId) ||
            (plan.automatic && person!=null)) false
        else checkRoundWrite(store.beginRoundWith(record) { editor,round ->
            eventStore.stageRound(editor,round,person,plan.selection(record.label))
        })
    }.getOrDefault(false)

    private fun checkRoundWrite(ok: Boolean): Boolean {
        if(store.roundWriteUnconfirmed) { eventStore.markUnconfirmed();storageUnconfirmed=true }
        return ok
    }
    private fun recoverRounds(): Boolean=checkRoundWrite(store.recoverPendingWith { edit,round -> eventStore.stageRound(edit,round) })
    private fun journalUpdate(ok: Boolean)=JournalUpdate(ok,store.history(),
        if(ok) eventStore.read(store.library().activeId) else null)

    override suspend fun finish(id: String): JournalUpdate=io("ROUND_FINISH_FAILED") {
        journalUpdate(checkRoundWrite(store.finishRoundWith(id) { edit,round -> eventStore.stageRound(edit,round) }))
    }.getOrDefault(JournalUpdate(false,emptyList()))

    override suspend fun recover(): JournalUpdate=io("ROUND_RECOVER_FAILED") {
        journalUpdate(recoverRounds())
    }.getOrDefault(JournalUpdate(false,emptyList()))

    override suspend fun importImage(uri: Uri,target: ImageTarget,library: EventLibrary): Result<EventLibrary> = io("IMAGE_IMPORT_FAILED") {
        val event=library.events.firstOrNull { it.id==target.eventId } ?: error("EVENT_CHANGED")
        check(store.library()==library && !eventStore.read(event.id).closed)
        check(event.wheel.segments.getOrNull(target.index)==target.previous)
        val id=assets.importImage(uri)
        val changed=event.copy(wheel=event.wheel.copy(segments=event.wheel.segments.mapIndexed { i,slot ->
            if(i==target.index) slot.copy(imageId=id) else slot
        }))
        val next=library.copy(events=library.events.map { if(it.id==event.id) changed else it })
        check(store.confirmLibrary(next))
        next
    }

    override suspend fun cleanup(library: EventLibrary): Result<ImageAssets.Cleanup> = io("IMAGE_CLEANUP_FAILED") {
        check(store.library()==library)
        check(store.confirmLibrary(library))
        assets.cleanup(library.referencedImages()+library.events.flatMap { eventStore.read(it.id).referencedImages() })
    }

    override suspend fun export(uri: Uri,data: List<ResultEntry>): Boolean=io("HISTORY_EXPORT_FAILED") {
        app.contentResolver.openOutputStream(uri,"wt")?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
            writer.write("\uFEFF")
            writer.write(Csv.row(listOf("Evento","Resultado","Fecha UTC de inicio","ID evento","ID ronda","Estado"))+"\r\n")
            data.forEach {
                writer.write(Csv.row(listOf(it.event,it.label,Instant.ofEpochMilli(it.time).toString(),it.eventId,it.roundId,it.status.name))+"\r\n")
            }
        } ?: error("OUTPUT_UNAVAILABLE")
        true
    }.getOrDefault(false)

    override suspend fun writeDraft(baseline: ShowSettings,draft: EditorDraft?): Boolean=io("DRAFT_WRITE_FAILED") {
        if(draft!=null && eventStore.read(baseline.id).closed) false else store.writeDraft(baseline,draft)
    }.getOrDefault(false)

    override suspend fun exportConfiguration(uri: Uri,library: EventLibrary): Boolean=io("CONFIG_EXPORT_FAILED") {
        val bytes=store.exportConfiguration(library).toByteArray(Charsets.UTF_8)
        require(bytes.size<=512*1024)
        app.contentResolver.openOutputStream(uri,"wt")?.use { it.write(bytes) } ?: error("OUTPUT_UNAVAILABLE")
        true
    }.getOrDefault(false)

    override suspend fun importConfiguration(uri: Uri,library: EventLibrary): Result<EventLibrary> = io("CONFIG_IMPORT_FAILED") {
        check(store.library()==library)
        require(uri.scheme=="content")
        val raw=app.contentResolver.openInputStream(uri)?.use { input ->
            val out=java.io.ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            while(true) {
                val n=input.read(buffer)
                if(n<0) break
                if(n==0) continue
                require(out.size().toLong()+n<=512L*1024)
                out.write(buffer,0,n)
            }
            out.toString("UTF-8")
        } ?: error("INPUT_UNAVAILABLE")
        val updated=store.importConfiguration(raw,library)
        check(store.confirmEditorSave(updated))
        updated
    }

    override suspend fun operations(eventId: String): Result<EventOperations> = io("OPS_READ_FAILED") { eventStore.read(eventId) }

    override suspend fun eventCommand(eventId: String,command: EventCommand): Result<OperationResult> = io("OPS_WRITE_FAILED") {
        check(store.library().activeId==eventId)
        if(command is EventCommand.Close) check(recoverRounds())
        else check(eventStore.read(eventId).winners.none { it.round.status==RoundStatus.PENDING })
        val operations=eventStore.read(eventId)
        val wheel=store.library().active.wheel
        when {
            command is EventCommand.SetDrawRules && command.rules.fixedPrize!=null &&
                operations.fixedPrizeFor(wheel,command.rules.fixedPrize)==null -> OperationResult.Rejected(OperationError.INVALID)
            command is EventCommand.EditGift && operations.giftRenameConflicts(wheel,command.giftId,command.label) ->
                OperationResult.Rejected(OperationError.DUPLICATE)
            else -> eventStore.apply(eventId,command,store.history())
        }
    }

    override suspend fun eventPhoto(eventId: String,giftId: String?,uri: Uri): Result<OperationResult> = io("OPS_PHOTO_FAILED") {
        check(store.library().activeId==eventId)
        val current=eventStore.read(eventId)
        check(!current.closed && (giftId==null || current.gifts.any { it.id==giftId }))
        val id=assets.importImage(uri)
        val command=if(giftId==null) EventCommand.Branding(current.branding.copy(logoId=id)) else EventCommand.SetPhoto(giftId,id)
        eventStore.apply(eventId,command,store.history())
    }

    override suspend fun eventReport(uri: Uri,eventId: String): Boolean=io("OPS_REPORT_FAILED") {
        val event=store.library().events.first { it.id==eventId }
        val rows=eventStore.read(eventId).report(event.wheel.title)
        app.contentResolver.openOutputStream(uri,"wt")?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
            writer.write("\uFEFF")
            rows.forEach { writer.write(Csv.row(it)+"\r\n") }
        } ?: error("OUTPUT_UNAVAILABLE")
        true
    }.getOrDefault(false)
    override suspend fun exportSecureEvent(uri: Uri,library: EventLibrary,password: CharArray): Boolean=io("SECURE_EXPORT_FAILED") {
        require(uri.scheme=="content")
        check(store.library()==library && store.readDraft(library)==null)
        app.contentResolver.openOutputStream(uri,"wt")?.use { portableBackup.write(it,library,password) } ?: error("OUTPUT_UNAVAILABLE")
        true
    }.getOrDefault(false)

    override suspend fun restoreSecureEvent(uri: Uri,library: EventLibrary,password: CharArray,approval: RestoreHistoryReview?): Result<RestoredEvent> = io("SECURE_RESTORE_FAILED") {
        require(uri.scheme=="content")
        check(store.library()==library && store.readDraft(library)==null)
        try {
            app.contentResolver.openInputStream(uri)?.use { portableBackup.restore(it,library,password,approval) } ?: error("INPUT_UNAVAILABLE")
        } catch(e: BackupWriteUnconfirmed) {
            storageUnconfirmed=true
            throw e
        }
    }
}
