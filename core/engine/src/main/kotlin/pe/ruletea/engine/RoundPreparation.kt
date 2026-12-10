package pe.ruletea.engine

/** Selection is independent of persistence, rendering and Android. */
fun interface WheelSelector {
    fun select(config: WheelConfig): Int
}

data class PreparedRound(val selectedIndex: Int,val record: RoundRecord)

/** Default production selection remains the cryptographically secure, uniform engine. */
class PrepareRound(private val selector: WheelSelector=WheelEngine()) {
    fun execute(config: WheelConfig,eventId: String,roundId: String,startedAt: Long): PreparedRound {
        require(eventId.isNotBlank() && roundId.isNotBlank() && startedAt>=0)
        val index=selector.select(config)
        require(index in config.segments.indices)
        return PreparedRound(index,RoundRecord(config.title,config.segments[index].label,startedAt,eventId,roundId,RoundStatus.PENDING))
    }
}

/** Storage port; implementations perform blocking disk operations on a caller-owned IO dispatcher. */
interface RoundRepository {
    fun history(): List<RoundRecord>
    fun beginRound(record: RoundRecord): Boolean
    fun finishRound(id: String): Boolean
    fun recoverPending(): Boolean
}
