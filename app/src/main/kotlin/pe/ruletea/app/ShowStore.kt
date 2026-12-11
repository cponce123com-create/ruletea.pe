package pe.ruletea.app

import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import pe.ruletea.engine.*
import java.util.UUID

/** Local persistence adapter. JSON is decoded here, never in the domain or rendering code. */
class ShowStore internal constructor(private val prefs: SharedPreferences,private val gate: StorageWriteGate) : RoundRepository {
    constructor(prefs: SharedPreferences): this(prefs,StorageWriteGate())
    companion object {
        const val MAX_EVENTS=EventLimits.MAX_EVENTS
        fun newEvent(title: String="Nuevo evento"): ShowSettings = ShowSettings(WheelConfig(title,List(12) { i ->
            Segment("Casilla "+(i+1),StageTheme.CHRISTMAS.colors[i%6])
        },45),id=UUID.randomUUID().toString())
    }
    private data class LibraryRead(val raw: String,val active: String?,val value: EventLibrary)
    private data class LedgerRead(val history: String,val pending: String?,val value: RoundLedger)
    private class ReadScope(var library: LibraryRead?=null,var ledger: LedgerRead?=null)
    private val reads=ThreadLocal<ReadScope>()
    internal fun <T> withSnapshots(block: ()->T): T {
        gate.checkHealthy()
        if(reads.get()!=null) return block()
        reads.set(ReadScope())
        return try { block() } finally { reads.remove() }
    }
    private val defaults=ShowSettings(WheelConfig("Chocolatada solidaria",List(24) { i ->
        Segment(listOf("Estrella","Regalo","Chocolate","Nieve","Sorpresa","Campana")[i%6],StageTheme.CHRISTMAS.colors[i%6])
    },45))
    internal fun decode(obj: JSONObject): ShowSettings {
        val a=obj.getJSONArray("segments")
        require(a.length() in 2..60)
        val wheel=WheelConfig(obj.getString("title"),List(a.length()) { i ->
            val item=a.getJSONObject(i)
            Segment(item.getString("label"),item.getLong("color"),item.optString("image","").takeIf(AssetRules::validId))
        },obj.getInt("seconds"))
        val theme=StageTheme.entries.firstOrNull { it.name==obj.optString("theme") } ?: StageTheme.CHRISTMAS
        return ShowSettings(wheel,theme,obj.optBoolean("sound",true),obj.optBoolean("effects",true),obj.optString("id","legacy"),RevealStyle.entries.firstOrNull { it.name==obj.optString("revealStyle") } ?: RevealStyle.CLASSIC,obj.optBoolean("reducedMotion",false),obj.optInt("volume",60).coerceIn(0,100),obj.optBoolean("externalDisplay",false),CameraView.entries.firstOrNull { it.name==obj.optString("cameraView") } ?: CameraView.FRONT,GraphicsProfile.entries.firstOrNull { it.name==obj.optString("graphics") } ?: GraphicsProfile.STANDARD,WheelFinish.entries.firstOrNull { it.name==obj.optString("finish") } ?: WheelFinish.GOLD,StageBackground.entries.firstOrNull { it.name==obj.optString("backdrop") } ?: StageBackground.THEMED,StageMix(obj.optBoolean("music",false),obj.optInt("musicVolume",25).coerceIn(0,100),obj.optBoolean("narration",false),obj.optInt("narrationVolume",65).coerceIn(0,100)))
    }
    internal fun encode(s: ShowSettings): JSONObject {
        val a=JSONArray()
        s.wheel.segments.forEach { a.put(JSONObject().put("label",it.label).put("color",it.color).put("image",it.imageId)) }
        return JSONObject().put("id",s.id).put("title",s.wheel.title).put("seconds",s.wheel.durationSeconds)
            .put("segments",a).put("theme",s.theme.name).put("sound",s.sound).put("effects",s.effects).put("revealStyle",s.revealStyle.name).put("reducedMotion",s.reducedMotion).put("volume",s.volume).put("externalDisplay",s.externalDisplay).put("cameraView",s.cameraView.name).put("graphics",s.graphics.name).put("finish",s.finish.name).put("backdrop",s.backdrop.name).put("music",s.mix.music).put("musicVolume",s.mix.musicVolume).put("narration",s.mix.narration).put("narrationVolume",s.mix.narrationVolume)
    }
    @Synchronized fun library(): EventLibrary {
        gate.checkHealthy()
        // Do not silently replace an existing malformed library with demo defaults.
        val raw=prefs.getString("events",null)
        if(raw!=null) {
            val active=prefs.getString("activeId",null)
            reads.get()?.library?.let { if(it.raw==raw && it.active==active) return it.value }
            val array=JSONArray(raw)
            require(array.length() in 1..MAX_EVENTS)
            val events=List(array.length()) { decode(array.getJSONObject(it)) }
            val value=EventLibrary(events,events.firstOrNull { it.id==active }?.id ?: events.first().id)
            reads.get()?.library=LibraryRead(raw,active,value)
            return value
        }
        val legacy=prefs.getString("config",null)
        val migrated=if(legacy==null) defaults else decode(JSONObject(legacy))
        return EventLibrary(listOf(migrated),migrated.id).also { check(confirmLibrary(it)) }
    }
    private fun libraryEditor(library: EventLibrary): SharedPreferences.Editor {
        gate.checkHealthy()
        require(library.events.isNotEmpty() && library.events.size<=MAX_EVENTS && library.events.any { it.id==library.activeId })
        val a=JSONArray()
        library.events.forEach { a.put(encode(it)) }
        return prefs.edit().putString("events",a.toString()).putString("activeId",library.activeId)
    }
    fun saveLibrary(library: EventLibrary) { check(confirmLibrary(library)) }
    /** Confirm the saved reference set on disk before deleting private thumbnails. */
    @Synchronized fun confirmLibrary(library: EventLibrary): Boolean=runCatching { gate.commit(libraryEditor(library)) }.getOrDefault(false)

    /** Save and remove the draft in one durable transaction, not two independent writes. */
    @Synchronized internal fun confirmEditorSave(library: EventLibrary): Boolean=runCatching {
        gate.commit(libraryEditor(library).remove("editorDraftV1"))
    }.getOrDefault(false)

    @Synchronized internal fun readDraft(library: EventLibrary): EditorDraft? {
        gate.checkHealthy()
        val raw=prefs.getString("editorDraftV1",null) ?: return null
        require(raw.length<=128*1024)
        val obj=JSONObject(raw)
        require(obj.getInt("version")==1)
        val draft=EditorDraft(decode(obj.getJSONObject("baseline")),obj.getString("title"),decode(obj.getJSONObject("value")))
        return draft.takeIf { it.isFor(library.active) && it.dirty }
    }
    @Synchronized internal fun writeDraft(baseline: ShowSettings,draft: EditorDraft?): Boolean=runCatching {
        if(library().active!=baseline) return false
        val edit=prefs.edit()
        if(draft==null || !draft.dirty) edit.remove("editorDraftV1")
        else {
            require(draft.isFor(baseline))
            val raw=JSONObject().put("version",1).put("baseline",encode(baseline)).put("title",draft.title)
                .put("value",encode(draft.value)).toString()
            require(raw.length<=128*1024)
            edit.putString("editorDraftV1",raw)
        }
        gate.commit(edit)
    }.getOrDefault(false)

    /** Portable settings-only format: deliberately excludes PIN, photos, history and round state. */
    internal fun exportConfiguration(library: EventLibrary): String {
        val array=JSONArray()
        library.events.forEach { event ->
            array.put(encode(event.copy(wheel=event.wheel.copy(segments=event.wheel.segments.map { it.copy(imageId=null) }))))
        }
        return JSONObject().put("format","ruletea-events").put("version",1).put("events",array).toString()
    }
    @Synchronized internal fun importConfiguration(raw: String,library: EventLibrary): EventLibrary {
        require(raw.length<=512*1024)
        val root=JSONObject(raw)
        require(root.getString("format")=="ruletea-events" && root.getInt("version")==1)
        val array=root.getJSONArray("events")
        require(array.length() in 1..MAX_EVENTS && array.length()+library.events.size<=MAX_EVENTS)
        val imported=List(array.length()) { index ->
            val source=decode(array.getJSONObject(index))
            source.copy(id=UUID.randomUUID().toString(),wheel=source.wheel.copy(segments=source.wheel.segments.map { it.copy(imageId=null) }))
        }
        return EventLibrary(library.events+imported,library.activeId)
    }
    internal fun decodeResult(item: JSONObject): ResultEntry=ResultEntry(
        item.getString("event"),item.getString("label"),item.getLong("time"),item.optString("eventId","legacy"),
        item.optString("roundId",""),if(item.has("status")) RoundStatus.valueOf(item.getString("status")) else RoundStatus.REVEALED
    )
    internal fun encodeResult(item: ResultEntry): JSONObject=JSONObject().put("event",item.event).put("label",item.label)
        .put("time",item.time).put("eventId",item.eventId).put("roundId",item.roundId).put("status",item.status.name)
    private fun ledger(): RoundLedger {
        gate.checkHealthy()
        val rawHistory=prefs.getString("history","[]") ?: "[]"
        val rawPending=prefs.getString("pendingRound",null)
        reads.get()?.ledger?.let { if(it.history==rawHistory && it.pending==rawPending) return it.value }
        val a=JSONArray(rawHistory)
        require(a.length()<=RoundLedger.LIMIT)
        val history=List(a.length()) { decodeResult(a.getJSONObject(it)) }
        val pending=rawPending?.let { raw ->
            decodeResult(JSONObject(raw)).also { require(it.roundId.isNotBlank() && it.status==RoundStatus.PENDING) }
        }
        val value=RoundLedger(history,pending)
        reads.get()?.ledger=LedgerRead(rawHistory,rawPending,value)
        return value
    }
    // SharedPreferences can update its in-memory value even when the disk commit fails.
    // Refuse new rounds in this process after an unconfirmed write.
    private val ledgerWriteFailed get()=gate.unconfirmed
    internal val roundWriteUnconfirmed get()=gate.unconfirmed
    private fun persistLedger(value: RoundLedger,stage: (SharedPreferences.Editor)->Unit = {}): Boolean {
        val a=JSONArray()
        value.history.forEach { a.put(encodeResult(it)) }
        val edit=prefs.edit().putString("history",a.toString())
        val pending=value.pending
        if(pending==null) edit.remove("pendingRound")
        else edit.putString("pendingRound",encodeResult(pending).toString())
        stage(edit)
        val saved=gate.commit(edit)
        if(!saved) Log.w("RuleteaStorage","ROUND_WRITE_UNCONFIRMED")
        return saved
    }
    @Synchronized override fun history(): List<ResultEntry> = runCatching { ledger().history }.getOrElse {
        Log.w("RuleteaStorage","ROUND_READ_UNAVAILABLE");emptyList()
    }
    @Synchronized override fun beginRound(record: ResultEntry): Boolean = beginRoundWith(record) { _,_ -> }
    @Synchronized internal fun beginRoundWith(record: ResultEntry,stage: (SharedPreferences.Editor,RoundRecord)->Unit): Boolean = runCatching {
        if(ledgerWriteFailed) return false
        val next=ledger().begin(record) ?: return false
        persistLedger(next) { edit -> stage(edit,checkNotNull(next.pending)) }
    }.getOrElse { Log.w("RuleteaStorage","ROUND_OPERATION_UNAVAILABLE");false }
    @Synchronized override fun finishRound(id: String): Boolean = finishRoundWith(id) { _,_ -> }
    @Synchronized internal fun finishRoundWith(id: String,stage: (SharedPreferences.Editor,RoundRecord)->Unit): Boolean = runCatching {
        if(ledgerWriteFailed) return false
        val current=ledger()
        val next=current.complete(id) ?: return false
        if(next==current) true else persistLedger(next) { edit -> stage(edit,next.history.first()) }
    }.getOrElse { Log.w("RuleteaStorage","ROUND_OPERATION_UNAVAILABLE");false }
    /** Preserve the selected outcome after process interruption; never draw again. */
    @Synchronized override fun recoverPending(): Boolean = recoverPendingWith { _,_ -> }
    @Synchronized internal fun recoverPendingWith(stage: (SharedPreferences.Editor,RoundRecord)->Unit): Boolean = runCatching {
        if(ledgerWriteFailed) return false
        val current=ledger()
        if(current.pending==null) true else {
            val next=current.recover()
            persistLedger(next) { edit -> stage(edit,next.history.first()) }
        }
    }.getOrElse { Log.w("RuleteaStorage","ROUND_RECOVERY_UNAVAILABLE");false }
    @Synchronized internal fun journalSnapshot(): RoundLedger=ledger()
    @Synchronized internal fun migrationHistory(): List<ResultEntry> {
        check(!ledgerWriteFailed)
        return ledger().history
    }
    @Synchronized internal fun backupHistory(): List<ResultEntry> {
        check(!ledgerWriteFailed)
        val current=ledger()
        check(current.pending==null)
        return current.history
    }
    @Synchronized internal fun pristine(library: EventLibrary): Boolean =
        library.events==listOf(defaults) && library.activeId==defaults.id &&
            backupHistory().isEmpty() && !prefs.contains("editorDraftV1")

    /** All preference records commit together. Files must already be durably staged. */
    @Synchronized internal fun restoreEvent(expected: EventLibrary,next: EventLibrary,history: List<ResultEntry>,
        stage: (SharedPreferences.Editor)->Unit): Boolean {
        check(!ledgerWriteFailed && library()==expected && ledger().pending==null && !prefs.contains("editorDraftV1"))
        val checked=RoundLedger(history)
        val rows=JSONArray()
        checked.history.forEach { rows.put(encodeResult(it)) }
        val edit=libraryEditor(next).putString("history",rows.toString()).remove("pendingRound")
        stage(edit)
        return gate.commit(edit)
    }
}
