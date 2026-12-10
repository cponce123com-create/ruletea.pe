package pe.ruletea.app

import pe.ruletea.engine.Segment
import pe.ruletea.engine.WheelConfig
import java.util.UUID

/** Reusable local presets. All segments remain equal and all participation is free. */
internal enum class EventTemplate(
    val display: String, val description: String, val theme: StageTheme,
    val count: Int, val seconds: Int, private val labels: List<String>,
    val reveal: RevealStyle=RevealStyle.CLASSIC
) {
    CUSTOM("Desde cero","Lienzo neutro para tus propias casillas",StageTheme.GOLD,12,30,listOf()),
    CHRISTMAS("Chocolatada","Estrellas, regalos y motivos navideños",StageTheme.CHRISTMAS,24,45,
        listOf("Estrella","Regalo","Chocolate","Campana","Nieve","Sorpresa"),RevealStyle.GIFT),
    FOREST("Selva","Naturaleza y colores cálidos",StageTheme.FOREST,18,35,
        listOf("Hoja","Flor","Mariposa","Río","Fruto","Sol"),RevealStyle.SPOTLIGHT),
    GALA("Gala","Reconocimientos y ceremonias",StageTheme.GOLD,12,40,
        listOf("Estrella","Medalla","Trofeo","Diploma","Reconocimiento","Distinción"),RevealStyle.SPOTLIGHT),
    FESTIVAL("Festival","Actividades y dinámicas de grupo",StageTheme.FESTIVAL,16,30,
        listOf("Música","Arte","Danza","Pregunta","Equipo","Actividad")),
    OCEAN("Océano","Motivos del mar y tonos azules",StageTheme.OCEAN,18,35,
        listOf("Ola","Coral","Delfín","Concha","Estrella marina","Brisa"),RevealStyle.SPOTLIGHT);

    fun create(title: String,segments: Int=count,duration: Int=seconds,stageTheme: StageTheme=theme): ShowSettings {
        val wheel=WheelConfig(title.trim(),List(segments.also { require(it in 2..60) }) { index ->
            Segment(if(labels.isEmpty()) "Casilla "+(index+1) else labels[index%labels.size],
                stageTheme.colors[index%stageTheme.colors.size])
        },duration)
        return ShowSettings(wheel,stageTheme,id=UUID.randomUUID().toString(),revealStyle=reveal)
    }
}

internal data class StudioActivitySummary(val confirmed: Int,val recovered: Int,val top: List<Pair<String,Int>>) {
    val total get()=confirmed+recovered
    companion object {
        fun from(history: List<ResultEntry>,eventId: String): StudioActivitySummary {
            val matching=history.filter { it.eventId==eventId }
            val confirmed=matching.filter { it.status==pe.ruletea.engine.RoundStatus.REVEALED }
            val recovered=matching.count { it.status==pe.ruletea.engine.RoundStatus.RECOVERED }
            val top=confirmed.groupingBy { it.label }.eachCount().entries
                .sortedWith(compareByDescending<Map.Entry<String,Int>> { it.value }.thenBy { it.key })
                .take(4).map { it.key to it.value }
            return StudioActivitySummary(confirmed.size,recovered,top)
        }
    }
}

/** Choose the higher contrast of opaque black and white for arbitrary segment colors. */
internal object StudioContrast {
    fun luminance(argb: Long): Double {
        fun linear(channel: Int): Double {
            val v=channel/255.0
            return if(v<=0.04045) v/12.92 else Math.pow((v+0.055)/1.055,2.4)
        }
        return 0.2126*linear(((argb shr 16) and 255).toInt())+
            0.7152*linear(((argb shr 8) and 255).toInt())+0.0722*linear((argb and 255).toInt())
    }
    fun ink(argb: Long): Long=if(luminance(argb)>0.179128784747792) 0xFF000000L else 0xFFFFFFFFL
    fun ratio(first: Long,second: Long): Double {
        val a=luminance(first);val b=luminance(second)
        return (maxOf(a,b)+0.05)/(minOf(a,b)+0.05)
    }
}
