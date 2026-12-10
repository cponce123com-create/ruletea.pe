package pe.ruletea.engine

object EventLimits {
    const val MAX_EVENTS=20
    fun requireValid(ids: List<String>,activeId: String) {
        require(ids.size in 1..MAX_EVENTS)
        require(ids.all { it.isNotBlank() })
        require(ids.distinct().size==ids.size)
        require(activeId in ids)
    }
}
