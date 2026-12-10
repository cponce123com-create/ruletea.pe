package pe.ruletea.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import pe.ruletea.engine.Segment
import pe.ruletea.engine.WheelConfig

enum class StageTheme(val display: String, val dark: Long, val light: Long, val accent: Long, val colors: List<Long>) {
    CHRISTMAS("Navidad",0xFF071D16,0xFF245D40,0xFFFFD480,listOf(0xFF236446,0xFFB52D40,0xFF855029,0xFF315D85,0xFF744A8C,0xFFAC812F)),
    FOREST("Selva",0xFF0C211A,0xFF396B40,0xFFFFD99B,listOf(0xFF386C36,0xFF94602E,0xFF236B61,0xFFBB7137,0xFF5E7842,0xFF724D38)),
    GOLD("Gala",0xFF13131F,0xFF3B344A,0xFFFFD480,listOf(0xFF363952,0xFF805A2F,0xFF474265,0xFF6D374E,0xFF376472,0xFF9B762E))
}

data class ShowSettings(val wheel: WheelConfig, val theme: StageTheme = StageTheme.CHRISTMAS, val sound: Boolean = true, val effects: Boolean = true)
data class ResultEntry(val event: String, val label: String, val time: Long)

class ShowStore(private val prefs: SharedPreferences) {
    private val defaults = ShowSettings(WheelConfig("Chocolatada solidaria", List(24) { i ->
        Segment(listOf("Estrella","Regalo","Chocolate","Nieve","Sorpresa","Campana")[i%6],StageTheme.CHRISTMAS.colors[i%6])
    },45))
    fun load(): ShowSettings = runCatching {
        val obj=JSONObject(prefs.getString("config","") ?: "")
        val a=obj.getJSONArray("segments")
        val wheel=WheelConfig(obj.getString("title"),List(a.length()) { i ->
            val item=a.getJSONObject(i)
            Segment(item.getString("label"),item.getLong("color"))
        },obj.getInt("seconds"))
        val theme=StageTheme.entries.firstOrNull { it.name==obj.optString("theme") } ?: StageTheme.CHRISTMAS
        ShowSettings(wheel,theme,obj.optBoolean("sound",true),obj.optBoolean("effects",true))
    }.getOrDefault(defaults)
    fun save(s: ShowSettings) {
        val a=JSONArray()
        s.wheel.segments.forEach { a.put(JSONObject().put("label",it.label).put("color",it.color)) }
        prefs.edit().putString("config",JSONObject().put("title",s.wheel.title).put("seconds",s.wheel.durationSeconds)
            .put("segments",a).put("theme",s.theme.name).put("sound",s.sound).put("effects",s.effects).toString()).apply()
    }
    fun history(): List<ResultEntry> = runCatching {
        val a=JSONArray(prefs.getString("history","[]") ?: "[]")
        List(a.length().coerceAtMost(100)) { i ->
            val item=a.getJSONObject(i)
            ResultEntry(item.getString("event"),item.getString("label"),item.getLong("time"))
        }
    }.getOrDefault(emptyList())
    fun append(entry: ResultEntry) {
        val a=JSONArray()
        (listOf(entry)+history()).take(100).forEach { a.put(JSONObject().put("event",it.event).put("label",it.label).put("time",it.time)) }
        prefs.edit().putString("history",a.toString()).apply()
    }
}
