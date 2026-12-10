package pe.ruletea.engine

/** Pure editor operations. Neither randomness nor segment sizes are changed here. */
object WheelEditing {
    fun <T> move(items: List<T>,from: Int,to: Int): List<T> {
        require(items.size in 2..60 && from in items.indices && to in items.indices)
        if(from==to) return items.toList()
        return items.toMutableList().apply { add(to,removeAt(from)) }
    }

    /** Deterministic best-effort separation of repeated labels, preserving every entry.
     * Not a promise of separation when one label dominates or at the circular seam.
     */
    fun <T> spread(items: List<T>,label: (T)->String): List<T> {
        require(items.size in 2..60)
        val groups=items.groupBy(label).mapValues { ArrayDeque(it.value) }.toMutableMap()
        val output=ArrayList<T>(items.size)
        var previous: String?=null
        while(output.size<items.size) {
            val next=groups.entries.filter { it.value.isNotEmpty() && it.key!=previous }
                .maxByOrNull { it.value.size }
                ?: groups.entries.filter { it.value.isNotEmpty() }.maxBy { it.value.size }
            output.add(next.value.removeFirst())
            previous=next.key
        }
        return output
    }

    /** Accept only opaque RGB; optional leading #. Never silently accept alpha. */
    fun parseRgb(text: String): Long? {
        val value=text.trim().removePrefix("#")
        if(!value.matches(Regex("[0-9a-fA-F]{6}"))) return null
        return 0xFF000000L or value.toLong(16)
    }
    fun rgbHex(color: Long): String {
        require(color in 0xFF000000L..0xFFFFFFFFL)
        return "#"+(color and 0xFFFFFFL).toString(16).uppercase(java.util.Locale.ROOT).padStart(6,'0')
    }
}

data class SegmentEdit(val label: String?=null,val color: Long?=null,val clearImage: Boolean=false) {
    init {
        require(label==null || (label.isNotBlank() && label.length<=40))
        require(color==null || color in 0xFF000000L..0xFFFFFFFFL)
    }
    fun apply(segment: Segment)=segment.copy(label=label ?: segment.label,color=color ?: segment.color,
        imageId=if(clearImage) null else segment.imageId)
}
