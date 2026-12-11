package pe.ruletea.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import pe.ruletea.engine.*

/** Separate per-event records; never included in the portable wheel-configuration backup. */
internal class EventOperationsStore(private val prefs: SharedPreferences,private val vault: EventOperationsVault,
    private val gate: StorageWriteGate=StorageWriteGate()) {
    // Only while a synchronous repository operation is running on its IO thread.
    // Recheck the gate and exact stored envelope on every read. Never trust a
    // decoded snapshot in a different operation or after a changed envelope.
    private data class VerifiedRead(val encrypted: String?,val legacy: String?,val value: EventOperations)
    private val readScope=ThreadLocal<MutableMap<String,VerifiedRead>>()
    internal fun <T> withVerifiedReads(block: ()->T): T {
        gate.checkHealthy()
        if(readScope.get()!=null) return block()
        readScope.set(mutableMapOf())
        return try { block() } finally { readScope.remove() }
    }
    private fun legacyKey(id: String)="eventOpsV1:"+id
    private fun key(id: String)="eventOpsV2:"+id
    private fun persist(id: String,raw: String) {
        // A missing key must never be recreated over any existing encrypted record.
        val create=!prefs.all.keys.any { it.startsWith("eventOpsV2:") }
        val sealed=vault.seal(id,raw,create)
        if(!gate.commit(prefs.edit().putString(key(id),sealed).remove(legacyKey(id)))) throw StorageUnconfirmed()
    }
    @Synchronized fun read(id: String): EventOperations {
        gate.checkHealthy()
        val encrypted=prefs.getString(key(id),null)
        val legacy=if(encrypted==null) prefs.getString(legacyKey(id),null) else null
        val cache=readScope.get()
        cache?.get(id)?.let { saved ->
            if(saved.encrypted==encrypted && saved.legacy==legacy) return saved.value
        }
        val raw=encrypted?.let { vault.open(id,it) } ?: legacy
        val value=if(raw==null) EventOperations(id) else decode(id,raw)
        // Validate before migrating; retain the legacy record until the encrypted write confirms.
        if(legacy!=null) persist(id,encode(value))
        // The library is limited to 20 events. A scope outside the repository
        // must not retain an unbounded number of decoded records.
        if(cache!=null && (cache.size<20 || cache.containsKey(id))) {
            val current=if(legacy!=null) prefs.getString(key(id),null) else encrypted
            cache[id]=VerifiedRead(current,null,value)
        }
        return value
    }
    @Synchronized fun apply(id:String,command:EventCommand,history:List<RoundRecord>): OperationResult {
        val result=read(id).reconcileLegacyAwards(history).apply(command,history)
        if(result is OperationResult.Saved) {
            val v=result.value
            persist(id,encode(v))
        }
        return result
    }
    @Synchronized fun reconcile(id: String,history: List<RoundRecord>): EventOperations {
        val previous=read(id)
        val updated=previous.reconcileLegacyAwards(history)
        if(updated!=previous) persist(id,encode(updated))
        return updated
    }
    /** Keep older awards from the destination journal before restore evicts it. */
    @Synchronized fun stageReconciled(editor: SharedPreferences.Editor,previous: EventOperations,history: List<RoundRecord>) {
        gate.checkHealthy()
        val updated=previous.reconcileLegacyAwards(history)
        if(updated!=previous) {
            val create=!prefs.all.keys.any { it.startsWith("eventOpsV2:") }
            editor.putString(key(updated.eventId),vault.seal(updated.eventId,encode(updated),create)).remove(legacyKey(updated.eventId))
        }
    }
    internal fun decode(id: String,raw: String): EventOperations {
        require(raw.length<=EventOperationsVault.MAX_CHARS)
        val o=JSONObject(raw)
        val version=o.getInt("version")
        require(version in 1..5 && o.getString("eventId")==id)
        fun <T> list(name:String,limit:Int,decode:(JSONObject)->T): List<T> {
            val a=o.getJSONArray(name)
            require(a.length()<=limit)
            return List(a.length()){decode(a.getJSONObject(it))}
        }
        val b=o.getJSONObject("branding")
        return EventOperations(id,
            list("gifts",EventOperations.GIFT_LIMIT){ row ->
                val previous=if(version<4 || !row.has("previousLabels")) emptySet() else row.getJSONArray("previousLabels").let { labels ->
                    require(labels.length()<=60)
                    List(labels.length()){labels.getString(it)}.also { require(it.distinct().size==it.size) }.toSet()
                }
                EventGift(row.getString("id"),row.getString("label"),row.getInt("quantity"),row.optString("image","").takeIf(String::isNotEmpty),
                    version>=4 && row.has("retired") && row.getBoolean("retired"),previous)
            },
            list("participants",EventOperations.PARTICIPANT_LIMIT){FreeParticipant(it.getString("id"),it.getString("alias"),version>=4 && it.has("retired") && it.getBoolean("retired"))},
            list("deliveries",EventOperations.DELIVERY_LIMIT){GiftDelivery(it.getString("round"),it.getString("gift"),it.getString("participant"),it.getString("label"),it.getLong("time"))},
            EventBranding(b.getString("organizer"),b.getString("sponsor"),b.getString("welcome"),b.optString("logo","").takeIf(String::isNotEmpty)),
            if(o.isNull("closedAt")) null else o.getLong("closedAt"),
            if(version==1) emptyList() else list("winners",EventOperations.WINNER_LIMIT) {
                WinnerRound(RoundRecord(it.getString("event"),it.getString("label"),it.getLong("time"),id,it.getString("round"),
                    RoundStatus.valueOf(it.getString("status"))),it.optString("participant","").takeIf(String::isNotEmpty),
                    if(version<3) DrawKind.PRIZE else DrawKind.valueOf(it.getString("kind")),
                    if(it.isNull("ticket")) null else it.getInt("ticket"),
                    it.optString("fixedPrize","").takeIf(String::isNotEmpty),
                    it.optString("linkedRound","").takeIf(String::isNotEmpty))
            },if(version<3) DrawRules() else DrawRules(DrawMode.valueOf(o.getString("drawMode")),o.optString("fixedPrize","").takeIf(String::isNotEmpty),if(version<4 || !o.has("excludeWinners")) true else o.getBoolean("excludeWinners")),
            if(version<5) emptyList() else list("legacyAwards",RoundLedger.LIMIT) {
                RoundRecord(it.getString("event"),it.getString("label"),it.getLong("time"),id,it.getString("round"),RoundStatus.REVEALED)
            })
    }
    internal fun encode(v: EventOperations): String {
        fun <T> array(items:List<T>,encode:(T)->JSONObject)=JSONArray().apply { items.forEach { put(encode(it)) } }
        val o=JSONObject().put("version",5).put("eventId",v.eventId)
            .put("drawMode",v.drawRules.mode.name).put("fixedPrize",v.drawRules.fixedPrize)
            .apply { if(!v.drawRules.excludeWinners) put("excludeWinners",false) }
            .put("gifts",array(v.gifts){JSONObject().put("id",it.id).put("label",it.label).put("quantity",it.quantity).put("image",it.imageId).apply {
                if(it.retired) put("retired",true)
                if(it.previousLabels.isNotEmpty()) put("previousLabels",JSONArray(it.previousLabels.sorted()))
            }})
            .put("participants",array(v.participants){JSONObject().put("id",it.id).put("alias",it.alias).apply { if(it.retired) put("retired",true) }})
            .put("deliveries",array(v.deliveries){JSONObject().put("round",it.roundId).put("gift",it.giftId).put("participant",it.participantId).put("label",it.resultLabel).put("time",it.time)})
            .put("branding",JSONObject().put("organizer",v.branding.organizer).put("sponsor",v.branding.sponsor).put("welcome",v.branding.welcome).put("logo",v.branding.logoId))
            .put("winners",array(v.winners){w -> JSONObject().put("event",w.round.event).put("round",w.round.roundId)
                .put("label",w.round.label).put("time",w.round.time).put("status",w.round.status.name)
                .put("participant",w.participantId).put("kind",w.kind.name).put("ticket",w.ticket)
                .put("fixedPrize",w.fixedPrize).put("linkedRound",w.linkedRoundId)})
            .put("legacyAwards",array(v.legacyAwards){JSONObject().put("event",it.event).put("label",it.label).put("time",it.time).put("round",it.roundId)})
            .put("closedAt",v.closedAt ?: JSONObject.NULL)
        return o.toString().also { require(it.length<=EventOperationsVault.MAX_CHARS) }
    }
    /** Stage the encrypted winner record in the same preferences transaction as the journal. */
    @Synchronized fun stageRound(editor: SharedPreferences.Editor,round: RoundRecord,person: FreeParticipant?=null,selection: DrawSelection?=null) {
        val id=round.eventId
        val current=read(id)
        val value=if(round.status==RoundStatus.PENDING) current.startWinner(round,person,selection) else current.capture(round)
        val create=!prefs.all.keys.any { it.startsWith("eventOpsV2:") }
        editor.putString(key(id),vault.seal(id,encode(value),create)).remove(legacyKey(id))
    }

    /** Stage encrypted data into the same preferences transaction as library/history. */
    @Synchronized fun stageRestored(editor: SharedPreferences.Editor,value: EventOperations,replacePristine: Boolean) {
        gate.checkHealthy()
        val id=value.eventId
        check(!prefs.contains(key(id)) && !prefs.contains(legacyKey(id)) || replacePristine && !read(id).hasData)
        val create=!prefs.all.keys.any { it.startsWith("eventOpsV2:") }
        if(value.hasData) editor.putString(key(id),vault.seal(id,encode(value),create))
        else editor.remove(key(id))
        editor.remove(legacyKey(id))
    }
    /** Only called after a closed event has been backed up and verified in full. */
    @Synchronized fun stageArchived(editor: SharedPreferences.Editor,id: String) {
        gate.checkHealthy()
        check(read(id).closed)
        editor.remove(key(id)).remove(legacyKey(id))
    }
    fun markUnconfirmed() { gate.block() }
}
