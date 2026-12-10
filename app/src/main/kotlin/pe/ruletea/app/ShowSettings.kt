package pe.ruletea.app

import pe.ruletea.engine.Segment
import pe.ruletea.engine.WheelConfig
import pe.ruletea.engine.RoundRecord
import pe.ruletea.engine.EventLimits

enum class StageTheme(val display: String, val dark: Long, val light: Long, val accent: Long, val colors: List<Long>) {
    CHRISTMAS("Navidad",0xFF071D16,0xFF245D40,0xFFFFD480,listOf(0xFF236446,0xFFB52D40,0xFF855029,0xFF315D85,0xFF744A8C,0xFFAC812F)),
    FOREST("Selva",0xFF0C211A,0xFF396B40,0xFFFFD99B,listOf(0xFF386C36,0xFF94602E,0xFF236B61,0xFFBB7137,0xFF5E7842,0xFF724D38)),
    GOLD("Gala",0xFF13131F,0xFF3B344A,0xFFFFD480,listOf(0xFF363952,0xFF805A2F,0xFF474265,0xFF6D374E,0xFF376472,0xFF9B762E)),
    OCEAN("Océano",0xFF081C30,0xFF155C79,0xFF8CE8FF,listOf(0xFF175B88,0xFF177A82,0xFF624989,0xFFB25141,0xFF386F75,0xFF3564AE)),
    FESTIVAL("Festival",0xFF251338,0xFF58346F,0xFFFFD989,listOf(0xFF943F89,0xFFBD5F30,0xFF347E89,0xFF6348A8,0xFFAB465B,0xFF52733E))
}

enum class RevealStyle(val display: String) {
    CLASSIC("Clásico"), GIFT("Regalo"), SPOTLIGHT("Tarjeta ceremonial")
}

enum class StageBackground(val display: String) {
    THEMED("Temático"), STUDIO("Estudio de luces"), CLEAN("Minimalista")
}

data class StageMix(val music: Boolean=false,val musicVolume: Int=25,val narration: Boolean=false,val narrationVolume: Int=65) {
    init { require(musicVolume in 0..100 && narrationVolume in 0..100) }
}

enum class CameraView(val display: String,val tilt: Float) {
    FRONT("Frontal",0f), STUDIO("Estudio",18f), CINEMA("Cinemática",28f)
}

enum class GraphicsProfile(val display: String,val textureLimit: Int,val sides: Int) {
    ECO("Económico",640,36), STANDARD("Equilibrado",960,64), DETAIL("Detalle",1400,96)
}

enum class WheelFinish(val display: String,val rim: List<Long>,val sideDark: Long,val sideLight: Long) {
    GOLD("Dorado",listOf(0xFF80501D,0xFFFFE8AB,0xFFB17B2A,0xFFFFE8AB,0xFF80501D),0xFF3E2710,0xFFD8A452),
    SILVER("Plateado",listOf(0xFF424952,0xFFF2F5F8,0xFF818B97,0xFFE9EFF5,0xFF424952),0xFF272E36,0xFFC5CFDC),
    BRONZE("Bronce",listOf(0xFF4C2D1E,0xFFFFCA99,0xFF96562E,0xFFD5A379,0xFF4C2D1E),0xFF362117,0xFFB87C4A)
}

data class ShowSettings(val wheel: WheelConfig, val theme: StageTheme=StageTheme.CHRISTMAS, val sound: Boolean=true, val effects: Boolean=true, val id: String="legacy", val revealStyle: RevealStyle=RevealStyle.CLASSIC, val reducedMotion: Boolean=false, val volume: Int=60, val externalDisplay: Boolean=false, val cameraView: CameraView=CameraView.FRONT, val graphics: GraphicsProfile=GraphicsProfile.STANDARD, val finish: WheelFinish=WheelFinish.GOLD, val backdrop: StageBackground=StageBackground.THEMED, val mix: StageMix=StageMix())
typealias ResultEntry = RoundRecord
data class EventLibrary(val events: List<ShowSettings>, val activeId: String) {
    init { EventLimits.requireValid(events.map { it.id },activeId) }
    val active: ShowSettings get() = events.firstOrNull { it.id==activeId } ?: events.first()
    fun referencedImages(): Set<String> = events.flatMap { event -> event.wheel.segments.mapNotNull { it.imageId } }.toSet()
}

