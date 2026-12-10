package pe.ruletea.engine

object Csv {
    // Prevent spreadsheet formula execution when opening user-entered labels.
    fun field(value: String): String {
        val cleaned = if(value.trimStart().firstOrNull() in listOf('=','+','-','@') ||
            value.firstOrNull() in listOf('\t','\r','\n')) "'"+value else value
        return "\""+cleaned.replace("\"","\"\"")+"\""
    }
    fun row(values: List<String>): String = values.joinToString(",") { field(it) }
}
