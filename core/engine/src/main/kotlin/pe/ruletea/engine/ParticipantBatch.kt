package pe.ruletea.engine

import java.util.Locale

/** Pure, bounded preview. Duplicate names are warnings, never silently removed. */
data class BatchName(val line: Int,val alias: String,val invalid: Boolean,val duplicate: Boolean)
data class ParticipantBatchPreview(val rows: List<BatchName>,val remaining: Int,val tooLarge: Boolean) {
    val duplicates get()=rows.count { it.duplicate }
    val invalid get()=rows.count { it.invalid }
    fun canRegister(confirmedDuplicates: Boolean): Boolean =
        !tooLarge && rows.isNotEmpty() && rows.size<=remaining && invalid==0 && (duplicates==0 || confirmedDuplicates)
}
object ParticipantBatch {
    const val MAX_TEXT=32_000
    private fun key(value: String)=value.lowercase(Locale.ROOT).replace(Regex("\\s+")," ")
    fun preview(raw: String,registered: List<FreeParticipant>): ParticipantBatchPreview {
        val remaining=(EventOperations.PARTICIPANT_LIMIT-registered.size).coerceAtLeast(0)
        if(raw.length>MAX_TEXT) return ParticipantBatchPreview(emptyList(),remaining,true)
        val seen=registered.mapTo(HashSet()) { key(it.alias) }
        val rows=raw.lineSequence().mapIndexedNotNull { index,line ->
            val alias=line.trim()
            if(alias.isEmpty()) null else BatchName(index+1,alias,
                alias.length>60 || alias.any { it.isISOControl() },!seen.add(key(alias)))
        }.take(EventOperations.PARTICIPANT_LIMIT+1).toList()
        return ParticipantBatchPreview(rows,remaining,rows.size>EventOperations.PARTICIPANT_LIMIT)
    }
}
