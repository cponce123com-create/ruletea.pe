package pe.ruletea.engine

import java.security.SecureRandom

data class Segment(val label: String, val color: Long, val imageId: String? = null) {
    init { require(label.isNotBlank() && label.length <= 40); require(color in 0xFF000000L..0xFFFFFFFFL); require(imageId==null || AssetRules.validId(imageId)) }
}

data class WheelConfig(val title: String, val segments: List<Segment>, val durationSeconds: Int) {
    init { require(title.isNotBlank() && title.length <= 80); require(segments.size in 2..60); require(durationSeconds in 10..90) }
}

class WheelEngine(private val random: SecureRandom = SecureRandom()) : WheelSelector {
    override fun select(config: WheelConfig): Int = random.nextInt(config.segments.size)
    companion object {
        fun targetAngle(current: Float, count: Int, selected: Int, turns: Int = 7): Float {
            require(current.isFinite() && count in 2..60 && selected in 0 until count && turns in 1..20)
            val normalized = ((current % 360f) + 360f) % 360f
            val target = (360f - (selected + 0.5f) * 360f / count) % 360f
            return current + turns * 360f + (target - normalized + 360f) % 360f
        }
        fun indexAtPointer(angle: Float, count: Int): Int {
            require(angle.isFinite() && count in 2..60)
            val local = ((-angle % 360f) + 360f) % 360f
            return (local / (360f / count)).toInt().coerceIn(0, count - 1)
        }
    }
}
