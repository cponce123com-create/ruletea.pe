package pe.ruletea.app

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicBoolean
import pe.ruletea.engine.*
import java.time.Instant

internal data class StudioBoot(val library: EventLibrary,val history: List<ResultEntry>,val recovered: Boolean,val draft: EditorDraft?=null,val draftWarning: Boolean=false,val operations: EventOperations=EventOperations(library.activeId))
internal data class JournalUpdate(val ok: Boolean,val history: List<ResultEntry>,val operations: EventOperations?=null)
internal data class ImageTarget(val eventId: String,val index: Int,val previous: Segment)

/** Narrow port for the saved Studio state; allows deterministic failure tests. */
internal interface StudioDataSource {
    val pins: PinStore
    val storageFailure: StateFlow<Boolean>? get()=null
    fun releaseSession() {}
    suspend fun initialize(): Result<StudioBoot>
    suspend fun save(library: EventLibrary): Boolean
    suspend fun begin(record: ResultEntry): Boolean
    suspend fun beginFor(record: ResultEntry,person: FreeParticipant?): Boolean = if(person==null) begin(record) else false
    suspend fun beginPlanned(record: ResultEntry,person: FreeParticipant?,plan: DrawPlan): Boolean=beginFor(record,person)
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
    suspend fun archiveSecureEvent(uri: Uri,library: EventLibrary,password: CharArray): Result<ArchivedEvent> = Result.failure(UnsupportedOperationException("ARCHIVE_UNAVAILABLE"))
}

/** IO boundary for the Studio. No Activity, Compose state or user-facing exception messages. */
internal class StudioRepository(
    context: Context,
    preferenceName: String="wheel",
    pinPreferenceName: String="admin_access",
    pinAlias: String="pe.ruletea.admin.pin.v1",
    gate: StorageWriteGate?=null
): StudioDataSource {
    private val app=context.applicationContext
    private val shared=StudioStorageRegistry.get(app,preferenceName,pinPreferenceName,pinAlias,gate)
    private val store get()=shared.store
    private val eventStore get()=shared.operations
    private val assets get()=shared.assets
    private val portableBackup get()=shared.backup
    private val documents get()=shared.documents
    override val pins get()=shared.pins
    override val storageFailure get()=shared.gate.failure
    private val token=Any()
    private val released=AtomicBoolean(false)
    private var liveRound: String?=null

    // Do not block the Activity's main thread on an in-flight IO transaction.
    // The next owner still waits on shared.lock before reading or recovering.
    override fun releaseSession() {
        released.set(true)
        shared.owner.compareAndSet(token,null)
    }

    private suspend fun <T> io(code: String,operation: ()->T): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(synchronized(shared.lock) {
                shared.gate.checkHealthy()
                check(!released.get() && shared.owner.get()===token) { "STUDIO_SESSION_NOT_OWNED" }
                store.withSnapshots { eventStore.withVerifiedReads(operation) }
            })
        } catch(e: CancellationException) { throw e }
        catch(e: Exception) { Log.w("RuleteaStudio",code);Result.failure(e) }
    }

    override suspend fun initialize(): Result<StudioBoot> = withContext(Dispatchers.IO) {
        var claimed=false
        try {
            Result.success(synchronized(shared.lock) {
                shared.gate.checkHealthy()
                check(!released.get())
                if(!shared.owner.compareAndSet(null,token)) throw StudioSessionOccupied()
                claimed=true
                check(!released.get())
                check(pins.initialize())
                store.withSnapshots { eventStore.withVerifiedReads {
                    val library=store.library()
                    // All events are still authenticated and validated before migration/recovery.
                    validateJournal(library)
                    val historical=store.migrationHistory().groupBy { it.eventId }
                    library.events.forEach { eventStore.reconcile(it.id,historical[it.id].orEmpty()) }
                    val recovered=recoverRounds()
                    if(recovered) validateJournal(library)
                    val activeOperations=eventStore.read(library.activeId)
                    val draft=runCatching { store.readDraft(library) }
                    StudioBoot(library,store.migrationHistory(),recovered,draft.getOrNull(),draft.isFailure,activeOperations)
                } }
            })
        } catch(e: CancellationException) {
            if(claimed) shared.owner.compareAndSet(token,null)
            throw e
        } catch(e: Exception) {
            if(claimed) shared.owner.compareAndSet(token,null)
            Log.w("RuleteaStudio","STUDIO_OPEN_FAILED")
            Result.failure(e)
        }
    }

    private fun validateJournal(library: EventLibrary): Set<String> = try {
        val ledger=store.journalSnapshot()
        val pending=ledger.pending
        require(pending==null || library.events.any { it.id==pending.eventId })
        val history=ledger.history.filter { it.roundId.isNotBlank() }.associateBy { it.roundId }
        val occupied=HashMap<String,String>()
        fun record(id: String,eventId: String) {
            if(id.isBlank()) return
            val before=occupied.put(id,eventId)
            require(before==null || before==eventId)
        }
        ledger.history.forEach { record(it.roundId,it.eventId) }
        pending?.let { record(it.roundId,it.eventId) }
        library.events.forEach { event ->
            val value=eventStore.read(event.id)
            val winnersById=value.winners.associateBy { it.round.roundId }
            value.winners.forEach { winner ->
                val row=winner.round
                record(row.roundId,event.id)
                if(row.status==RoundStatus.PENDING) require(row==pending)
                else {
                    require(pending?.roundId!=row.roundId)
                    history[row.roundId]?.let { require(it==row) }
                }
            }
            value.legacyAwards.forEach { row ->
                record(row.roundId,event.id)
                if(row.roundId.isNotBlank()) {
                    require(pending?.roundId!=row.roundId)
                    history[row.roundId]?.let { require(it==row) }
                }
            }
            value.deliveries.forEach { delivery ->
                record(delivery.roundId,event.id)
                require(pending?.roundId!=delivery.roundId)
                history[delivery.roundId]?.let { row ->
                    val winner=winnersById[row.roundId]
                    require(row.status==RoundStatus.REVEALED && (if(winner==null) row.label else winner.prizeLabel)==delivery.resultLabel)
                }
            }
        }
        // Journal-only pending records from old versions are recoverable, not fabricated.
        if(pending!=null) require(!eventStore.read(pending.eventId).closed)
        occupied.keys.toSet()
    } catch(e: Exception) {
        // Never continue with an inconsistent journal/operations snapshot.
        shared.gate.block()
        throw e
    }

    private fun requireIdle() { check(liveRound==null && store.journalSnapshot().pending==null) }

    /** Explicit user saves and stage launch require confirmation on disk, not just apply(). */
    override suspend fun save(library: EventLibrary): Boolean=io("LIBRARY_SAVE_FAILED") {
        requireIdle()
        val previous=store.library()
        val nextById=library.events.associateBy { it.id }
        // Closed records are historical snapshots, not editable configurations.
        for(old in previous.events) {
            val next=nextById[old.id]
            val operations=eventStore.read(old.id)
            check(next!=null || !operations.hasData)
            check(!operations.closed || next==old)
        }
        check(store.confirmEditorSave(library))
        true
    }.getOrDefault(false)

    override suspend fun begin(record: ResultEntry): Boolean=beginFor(record,null)
    override suspend fun beginFor(record: ResultEntry,person: FreeParticipant?): Boolean=beginChecked(record,person,null)
    override suspend fun beginPlanned(record: ResultEntry,person: FreeParticipant?,plan: DrawPlan): Boolean=beginChecked(record,person,plan)
    private suspend fun beginChecked(record: ResultEntry,person: FreeParticipant?,expectedPlan: DrawPlan?): Boolean=io("ROUND_BEGIN_FAILED") {
        requireIdle()
        val library=store.library()
        val event=library.active
        if(record.roundId in validateJournal(library)) return@io false
        val ops=eventStore.reconcile(event.id,store.migrationHistory())
        val plan=ops.drawPlan(event.wheel)
        if(event.id!=record.eventId || record.roundId.isBlank() || record.time<0 || plan==null ||
            plan.options.none { it.recordLabel==record.label } || !ops.canCapture(record.roundId) ||
            (plan.automatic && person!=null) || (expectedPlan!=null && plan!=expectedPlan)) false
        else checkRoundWrite(store.beginRoundWith(record) { editor,round ->
            eventStore.stageRound(editor,round,person,plan.selection(record.label))
        }).also { if(it) liveRound=record.roundId }
    }.getOrDefault(false)

    private fun checkRoundWrite(ok: Boolean): Boolean {
        if(store.roundWriteUnconfirmed) shared.gate.block()
        return ok
    }
    private fun recoverRounds(): Boolean=checkRoundWrite(store.recoverPendingWith { edit,round -> eventStore.stageRound(edit,round) })
    private fun journalUpdate(ok: Boolean): JournalUpdate = if(!ok) JournalUpdate(false,emptyList()) else {
        val library=store.library()
        validateJournal(library)
        JournalUpdate(true,store.migrationHistory(),eventStore.read(library.activeId))
    }

    override suspend fun finish(id: String): JournalUpdate=io("ROUND_FINISH_FAILED") {
        val pending=store.journalSnapshot().pending
        if(pending!=null && (liveRound!=id || pending.roundId!=id)) JournalUpdate(false,emptyList())
        else {
            val ok=checkRoundWrite(store.finishRoundWith(id) { edit,round -> eventStore.stageRound(edit,round) })
            if(ok && liveRound==id) liveRound=null
            journalUpdate(ok)
        }
    }.getOrDefault(JournalUpdate(false,emptyList()))

    override suspend fun recover(): JournalUpdate=io("ROUND_RECOVER_FAILED") {
        if(liveRound!=null) JournalUpdate(false,emptyList()) else {
            validateJournal(store.library())
            journalUpdate(recoverRounds())
        }
    }.getOrDefault(JournalUpdate(false,emptyList()))

    override suspend fun importImage(uri: Uri,target: ImageTarget,library: EventLibrary): Result<EventLibrary> = io("IMAGE_IMPORT_FAILED") {
        requireIdle()
        val event=library.events.firstOrNull { it.id==target.eventId } ?: error("EVENT_CHANGED")
        check(store.library()==library && store.readDraft(library)==null && !eventStore.read(event.id).closed)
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
        requireIdle()
        check(store.library()==library && store.readDraft(library)==null)
        check(store.confirmLibrary(library))
        assets.cleanup(library.referencedImages()+library.events.flatMap { eventStore.read(it.id).referencedImages() })
    }

    override suspend fun export(uri: Uri,data: List<ResultEntry>): Boolean=io("HISTORY_EXPORT_FAILED") {
        val csv=buildString {
            append("\uFEFF")
            append(Csv.row(listOf("Evento","Resultado","Fecha UTC de inicio","ID evento","ID ronda","Estado"))+"\r\n")
            data.forEach { append(Csv.row(listOf(it.event,it.label,Instant.ofEpochMilli(it.time).toString(),it.eventId,it.roundId,it.status.name))+"\r\n") }
        }.toByteArray(Charsets.UTF_8)
        documents.bytes(uri,csv)
        true
    }.getOrDefault(false)

    override suspend fun writeDraft(baseline: ShowSettings,draft: EditorDraft?): Boolean=io("DRAFT_WRITE_FAILED") {
        requireIdle()
        if(draft!=null && eventStore.read(baseline.id).closed) false else store.writeDraft(baseline,draft)
    }.getOrDefault(false)

    override suspend fun exportConfiguration(uri: Uri,library: EventLibrary): Boolean=io("CONFIG_EXPORT_FAILED") {
        val bytes=store.exportConfiguration(library).toByteArray(Charsets.UTF_8)
        require(bytes.size<=512*1024)
        documents.bytes(uri,bytes)
        true
    }.getOrDefault(false)

    override suspend fun importConfiguration(uri: Uri,library: EventLibrary): Result<EventLibrary> = io("CONFIG_IMPORT_FAILED") {
        requireIdle()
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
        requireIdle()
        check(store.library().activeId==eventId)
        check(eventStore.read(eventId).winners.none { it.round.status==RoundStatus.PENDING })
        val operations=eventStore.read(eventId)
        val wheel=store.library().active.wheel
        when {
            command is EventCommand.SetDrawRules && command.rules.fixedPrize!=null &&
                operations.fixedPrizeFor(wheel,command.rules.fixedPrize)==null -> OperationResult.Rejected(OperationError.INVALID)
            command is EventCommand.EditGift && operations.giftRenameConflicts(wheel,command.giftId,command.label) ->
                OperationResult.Rejected(OperationError.DUPLICATE)
            else -> eventStore.apply(eventId,command,store.migrationHistory())
        }
    }

    override suspend fun eventPhoto(eventId: String,giftId: String?,uri: Uri): Result<OperationResult> = io("OPS_PHOTO_FAILED") {
        requireIdle()
        check(store.library().activeId==eventId)
        val current=eventStore.read(eventId)
        check(!current.closed && (giftId==null || current.gifts.any { it.id==giftId }))
        val id=assets.importImage(uri)
        val command=if(giftId==null) EventCommand.Branding(current.branding.copy(logoId=id)) else EventCommand.SetPhoto(giftId,id)
        eventStore.apply(eventId,command,store.migrationHistory())
    }

    override suspend fun eventReport(uri: Uri,eventId: String): Boolean=io("OPS_REPORT_FAILED") {
        val event=store.library().events.first { it.id==eventId }
        val rows=eventStore.read(eventId).report(event.wheel.title)
        val csv=buildString { append("\uFEFF");rows.forEach { append(Csv.row(it)+"\r\n") } }.toByteArray(Charsets.UTF_8)
        documents.bytes(uri,csv)
        true
    }.getOrDefault(false)
    override suspend fun exportSecureEvent(uri: Uri,library: EventLibrary,password: CharArray): Boolean=io("SECURE_EXPORT_FAILED") {
        require(uri.scheme=="content")
        check(store.library()==library && store.readDraft(library)==null)
        documents.encrypted(uri) { portableBackup.write(it,library,password) }
        true
    }.getOrDefault(false)

    override suspend fun archiveSecureEvent(uri: Uri,library: EventLibrary,password: CharArray): Result<ArchivedEvent> = io("SECURE_ARCHIVE_FAILED") {
        requireIdle()
        require(uri.scheme=="content")
        check(store.library()==library && store.readDraft(library)==null)
        validateJournal(library)
        portableBackup.archive(library,password,
            { produce -> documents.encrypted(uri,produce) },
            { app.contentResolver.openInputStream(uri) ?: error("ARCHIVE_READ_UNAVAILABLE") })
    }
    override suspend fun restoreSecureEvent(uri: Uri,library: EventLibrary,password: CharArray,approval: RestoreHistoryReview?): Result<RestoredEvent> = io("SECURE_RESTORE_FAILED") {
        requireIdle()
        require(uri.scheme=="content")
        check(store.library()==library && store.readDraft(library)==null)
        try {
            app.contentResolver.openInputStream(uri)?.use { portableBackup.restore(it,library,password,approval) } ?: error("INPUT_UNAVAILABLE")
        } catch(e: BackupWriteUnconfirmed) {
            shared.gate.block()
            throw e
        }
    }
}
