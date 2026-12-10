package pe.ruletea.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import pe.ruletea.engine.Segment
import pe.ruletea.engine.AssetRules
import pe.ruletea.engine.WheelConfig
import pe.ruletea.engine.RoundRecord
import pe.ruletea.engine.RoundStatus
import pe.ruletea.engine.RoundLedger
import java.util.UUID

enum class StageTheme(val display: String, val dark: Long, val light: Long, val accent: Long, val colors: List<Long>) {
    CHRISTMAS("Navidad",0xFF071D16,0xFF245D40,0xFFFFD480,listOf(0xFF236446,0xFFB52D40,0xFF855029,0xFF315D85,0xFF744A8C,0xFFAC812F)),
    FOREST("Selva",0xFF0C211A,0xFF396B40,0xFFFFD99B,listOf(0xFF386C36,0xFF94602E,0xFF236B61,0xFFBB7137,0xFF5E7842,0xFF724D38)),
    GOLD("Gala",0xFF13131F,0xFF3B344A,0xFFFFD480,listOf(0xFF363952,0xFF805A2F,0xFF474265,0xFF6D374E,0xFF376472,0xFF9B762E)),
    OCEAN("Océano",0xFF081C30,0xFF155C79,0xFF8CE8FF,listOf(0xFF175B88,0xFF177A82,0xFF624989,0xFFB25141,0xFF386F75,0xFF3564AE)),
    FESTIVAL("Festival",0xFF251338,0xFF58346F,0xFFFFD989,listOf(0xFF943F89,0xFFBD5F30,0xFF347E89,0xFF6348A8,0xFFAB465B,0xFF52733E))
}

enum class RevealStyle(val display: String) {
    CLASSIC("Clásico"), GIFT("Regalo"), SPOTLIGHT("Tarjeta ceremonial")
}

enum class CameraView(val display: String,val tilt: Float) {
    FRONT("Frontal",0f), STUDIO("Estudio",18f), CINEMA("Cinemática",28f)
}

enum class GraphicsProfile(val display: String,val textureLimit: Int,val sides: Int) {
    ECO("Económico",640,36), STANDARD("Equilibrado",960,64), DETAIL("Detalle",1400,96)
}

enum class WheelFinish(val display: String,val rim: List<Long>,val sideDark: Long,val sideLight: Long) {
    GOLD("Dorado",listOf(0xFF80501D,0xFFFFE8AB,0xFFB17B2A,0xFFFFE8AB,0xFF80501D),0xFF3E2710,0xFFD8A452),
    SILVER("Plateado",listOf(0xFF424952,0xFFF2F5F8,0xFF818B97,0xFFE9EFF5,0xFF424952),0xFF272E36,0xFFC5CFDC),
    BRONZE("Bronce",listOf(0xFF4C2D1E,0xFFFFCA99,0xFF96562E,0xFFD5A379,0xFF4C2D1E),0xFF362117,0xFFB87C4A)
}

data class ShowSettings(val wheel: WheelConfig, val theme: StageTheme=StageTheme.CHRISTMAS, val sound: Boolean=true, val effects: Boolean=true, val id: String="legacy", val revealStyle: RevealStyle=RevealStyle.CLASSIC, val reducedMotion: Boolean=false, val volume: Int=60, val externalDisplay: Boolean=false, val cameraView: CameraView=CameraView.FRONT, val graphics: GraphicsProfile=GraphicsProfile.STANDARD, val finish: WheelFinish=WheelFinish.GOLD)
typealias ResultEntry = RoundRecord
data class EventLibrary(val events: List<ShowSettings>, val activeId: String) {
    val active: ShowSettings get() = events.firstOrNull { it.id==activeId } ?: events.first()
    fun referencedImages(): Set<String> = events.flatMap { event -> event.wheel.segments.mapNotNull { it.imageId } }.toSet()
}

class ShowStore(private val prefs: SharedPreferences) {
    companion object {
        const val MAX_EVENTS=20
        fun newEvent(title: String="Nuevo evento"): ShowSettings = ShowSettings(WheelConfig(title,List(12) { i ->
            Segment("Casilla "+(i+1),StageTheme.CHRISTMAS.colors[i%6])
        },45),id=UUID.randomUUID().toString())
    }
    private val defaults=ShowSettings(WheelConfig("Chocolatada solidaria",List(24) { i ->
        Segment(listOf("Estrella","Regalo","Chocolate","Nieve","Sorpresa","Campana")[i%6],StageTheme.CHRISTMAS.colors[i%6])
    },45))
    private fun decode(obj: JSONObject): ShowSettings {
        val a=obj.getJSONArray("segments")
        val wheel=WheelConfig(obj.getString("title"),List(a.length()) { i ->
            val item=a.getJSONObject(i)
            Segment(item.getString("label"),item.getLong("color"),item.optString("image","").takeIf(AssetRules::validId))
        },obj.getInt("seconds"))
        val theme=StageTheme.entries.firstOrNull { it.name==obj.optString("theme") } ?: StageTheme.CHRISTMAS
        return ShowSettings(wheel,theme,obj.optBoolean("sound",true),obj.optBoolean("effects",true),obj.optString("id","legacy"),RevealStyle.entries.firstOrNull { it.name==obj.optString("revealStyle") } ?: RevealStyle.CLASSIC,obj.optBoolean("reducedMotion",false),obj.optInt("volume",60).coerceIn(0,100),obj.optBoolean("externalDisplay",false),CameraView.entries.firstOrNull { it.name==obj.optString("cameraView") } ?: CameraView.FRONT,GraphicsProfile.entries.firstOrNull { it.name==obj.optString("graphics") } ?: GraphicsProfile.STANDARD,WheelFinish.entries.firstOrNull { it.name==obj.optString("finish") } ?: WheelFinish.GOLD)
    }
    private fun encode(s: ShowSettings): JSONObject {
        val a=JSONArray()
        s.wheel.segments.forEach { a.put(JSONObject().put("label",it.label).put("color",it.color).put("image",it.imageId)) }
        return JSONObject().put("id",s.id).put("title",s.wheel.title).put("seconds",s.wheel.durationSeconds)
            .put("segments",a).put("theme",s.theme.name).put("sound",s.sound).put("effects",s.effects).put("revealStyle",s.revealStyle.name).put("reducedMotion",s.reducedMotion).put("volume",s.volume).put("externalDisplay",s.externalDisplay).put("cameraView",s.cameraView.name).put("graphics",s.graphics.name).put("finish",s.finish.name)
    }
    fun library(): EventLibrary {
        val existing=runCatching {
            val a=JSONArray(prefs.getString("events","[]") ?: "[]")
            List(a.length().coerceAtMost(MAX_EVENTS)) { decode(a.getJSONObject(it)) }.distinctBy { it.id }
        }.getOrDefault(emptyList())
        if(existing.isNotEmpty()) {
            val saved=prefs.getString("activeId",existing.first().id)
            return EventLibrary(existing,existing.firstOrNull { it.id==saved }?.id ?: existing.first().id)
        }
        val migrated=runCatching { decode(JSONObject(prefs.getString("config","") ?: "")) }.getOrDefault(defaults)
        return EventLibrary(listOf(migrated),migrated.id).also { saveLibrary(it) }
    }
    private fun libraryEditor(library: EventLibrary): SharedPreferences.Editor {
        require(library.events.isNotEmpty() && library.events.size<=MAX_EVENTS && library.events.any { it.id==library.activeId })
        val a=JSONArray()
        library.events.forEach { a.put(encode(it)) }
        return prefs.edit().putString("events",a.toString()).putString("activeId",library.activeId)
    }
    fun saveLibrary(library: EventLibrary) { libraryEditor(library).apply() }
    /** Confirm the saved reference set on disk before deleting private thumbnails. */
    fun confirmLibrary(library: EventLibrary): Boolean=runCatching { libraryEditor(library).commit() }.getOrDefault(false)
    private fun decodeResult(item: JSONObject): ResultEntry=ResultEntry(
        item.getString("event"),item.getString("label"),item.getLong("time"),item.optString("eventId","legacy"),
        item.optString("roundId",""),RoundStatus.entries.firstOrNull { it.name==item.optString("status") } ?: RoundStatus.REVEALED
    )
    private fun encodeResult(item: ResultEntry): JSONObject=JSONObject().put("event",item.event).put("label",item.label)
        .put("time",item.time).put("eventId",item.eventId).put("roundId",item.roundId).put("status",item.status.name)
    private fun ledger(): RoundLedger {
        val a=JSONArray(prefs.getString("history","[]") ?: "[]")
        val history=List(a.length().coerceAtMost(RoundLedger.LIMIT)) { decodeResult(a.getJSONObject(it)) }
        val pending=prefs.getString("pendingRound",null)?.let { raw ->
            decodeResult(JSONObject(raw)).also { require(it.roundId.isNotBlank() && it.status==RoundStatus.PENDING) }
        }
        return RoundLedger(history,pending)
    }
    // SharedPreferences can update its in-memory value even when the disk commit fails.
    // Refuse new rounds in this process after an unconfirmed write.
    private var ledgerWriteFailed=false
    private fun persistLedger(value: RoundLedger): Boolean {
        val a=JSONArray()
        value.history.forEach { a.put(encodeResult(it)) }
        val edit=prefs.edit().putString("history",a.toString())
        val pending=value.pending
        if(pending==null) edit.remove("pendingRound")
        else edit.putString("pendingRound",encodeResult(pending).toString())
        val saved=edit.commit()
        if(!saved) ledgerWriteFailed=true
        return saved
    }
    @Synchronized fun history(): List<ResultEntry> = runCatching { ledger().history }.getOrDefault(emptyList())
    @Synchronized fun beginRound(record: ResultEntry): Boolean = runCatching {
        if(ledgerWriteFailed) return false
        val next=ledger().begin(record) ?: return false
        persistLedger(next)
    }.getOrDefault(false)
    @Synchronized fun finishRound(id: String): Boolean = runCatching {
        if(ledgerWriteFailed) return false
        val next=ledger().complete(id) ?: return false
        persistLedger(next)
    }.getOrDefault(false)
    /** Preserve the preselected demo outcome after process interruption; never draw again. */
    @Synchronized fun recoverPending(): Boolean = runCatching {
        if(ledgerWriteFailed) return false
        val current=ledger()
        if(current.pending==null) true else persistLedger(current.recover())
    }.getOrDefault(false)
}
