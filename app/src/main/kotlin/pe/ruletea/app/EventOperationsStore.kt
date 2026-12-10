package pe.ruletea.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import pe.ruletea.engine.*

/** Separate per-event records; never included in the portable wheel-configuration backup. */
internal class EventOperationsStore(private val prefs: SharedPreferences,private val vault: EventOperationsVault) {
    private var failed=false
    private fun legacyKey(id: String)="eventOpsV1:"+id
    private fun key(id: String)="eventOpsV2:"+id
    private fun persist(id: String,raw: String) {
        // A missing key must never be recreated over any existing encrypted record.
        val create=!prefs.all.keys.any { it.startsWith("eventOpsV2:") }
        val sealed=vault.seal(id,raw,create)
        if(!prefs.edit().putString(key(id),sealed).remove(legacyKey(id)).commit()) {
            failed=true;error("OPS_WRITE_UNCONFIRMED")
        }
    }
    @Synchronized fun read(id: String): EventOperations {
        check(!failed) { "OPS_STORAGE_UNCONFIRMED" }
        val encrypted=prefs.getString(key(id),null)
        val legacy=if(encrypted==null) prefs.getString(legacyKey(id),null) else null
        val raw=encrypted?.let { vault.open(id,it) } ?: legacy ?: return EventOperations(id)
        val value=decode(id,raw)
        // Validate before migrating; retain the legacy record until the encrypted write confirms.
        if(legacy!=null) persist(id,legacy)
        return value
    }
    @Synchronized fun apply(id:String,command:EventCommand,history:List<RoundRecord>): OperationResult {
        val result=read(id).apply(command,history)
        if(result is OperationResult.Saved) {
            val v=result.value
            persist(id,encode(v))
        }
        return result
    }
    internal fun decode(id: String,raw: String): EventOperations {
        require(raw.length<=EventOperationsVault.MAX_CHARS)
        val o=JSONObject(raw)
        require(o.getInt("version")==1 && o.getString("eventId")==id)
        fun <T> list(name:String,limit:Int,decode:(JSONObject)->T): List<T> {
            val a=o.getJSONArray(name)
            require(a.length()<=limit)
            return List(a.length()){decode(a.getJSONObject(it))}
        }
        val b=o.getJSONObject("branding")
        return EventOperations(id,
            list("gifts",EventOperations.GIFT_LIMIT){EventGift(it.getString("id"),it.getString("label"),it.getInt("quantity"),it.optString("image","").takeIf(String::isNotEmpty))},
            list("participants",EventOperations.PARTICIPANT_LIMIT){FreeParticipant(it.getString("id"),it.getString("alias"))},
            list("deliveries",EventOperations.DELIVERY_LIMIT){GiftDelivery(it.getString("round"),it.getString("gift"),it.getString("participant"),it.getString("label"),it.getLong("time"))},
            EventBranding(b.getString("organizer"),b.getString("sponsor"),b.getString("welcome"),b.optString("logo","").takeIf(String::isNotEmpty)),
            if(o.isNull("closedAt")) null else o.getLong("closedAt"))
    }
    internal fun encode(v: EventOperations): String {
        fun <T> array(items:List<T>,encode:(T)->JSONObject)=JSONArray().apply { items.forEach { put(encode(it)) } }
        val o=JSONObject().put("version",1).put("eventId",v.eventId)
            .put("gifts",array(v.gifts){JSONObject().put("id",it.id).put("label",it.label).put("quantity",it.quantity).put("image",it.imageId)})
            .put("participants",array(v.participants){JSONObject().put("id",it.id).put("alias",it.alias)})
            .put("deliveries",array(v.deliveries){JSONObject().put("round",it.roundId).put("gift",it.giftId).put("participant",it.participantId).put("label",it.resultLabel).put("time",it.time)})
            .put("branding",JSONObject().put("organizer",v.branding.organizer).put("sponsor",v.branding.sponsor).put("welcome",v.branding.welcome).put("logo",v.branding.logoId))
            .put("closedAt",v.closedAt ?: JSONObject.NULL)
        return o.toString().also { require(it.length<=EventOperationsVault.MAX_CHARS) }
    }
    /** Stage encrypted data into the same preferences transaction as library/history. */
    @Synchronized fun stageRestored(editor: SharedPreferences.Editor,value: EventOperations,replacePristine: Boolean) {
        check(!failed)
        val id=value.eventId
        check(!prefs.contains(key(id)) && !prefs.contains(legacyKey(id)) || replacePristine && !read(id).hasData)
        val create=!prefs.all.keys.any { it.startsWith("eventOpsV2:") }
        if(value.hasData) editor.putString(key(id),vault.seal(id,encode(value),create))
        else editor.remove(key(id))
        editor.remove(legacyKey(id))
    }
    fun markUnconfirmed() { failed=true }
}
