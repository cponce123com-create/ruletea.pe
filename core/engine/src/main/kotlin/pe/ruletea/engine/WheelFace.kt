package pe.ruletea.engine

import kotlin.math.*

enum class WheelLabelMode { FULL, ORIGINAL_NUMBERS, ORIGINAL_PREFIXES, SLOT_REFERENCES }

/** Visual codes only; never change segment labels, order, tickets, or selection. */
class WheelFace(val segments: List<Segment>) {
    init { require(segments.size in 2..60) }
    private val digits=Regex("[0-9]{1,3}")
    private val prefix=Regex("([0-9]{1,3}) · .+")
    private val prefixes=segments.map { prefix.matchEntire(it.label)?.groupValues?.get(1) }
    val mode=when {
        segments.size<=36 -> WheelLabelMode.FULL
        segments.all { digits.matches(it.label) } && segments.map { it.label.toInt() }.distinct().size==segments.size -> WheelLabelMode.ORIGINAL_NUMBERS
        prefixes.all { it!=null } && prefixes.map { it?.toInt() }.distinct().size==segments.size -> WheelLabelMode.ORIGINAL_PREFIXES
        else -> WheelLabelMode.SLOT_REFERENCES
    }
    val compact get()=mode!=WheelLabelMode.FULL
    val needsLegend get()=mode==WheelLabelMode.ORIGINAL_PREFIXES || mode==WheelLabelMode.SLOT_REFERENCES
    fun code(index: Int): String=when(mode) {
        WheelLabelMode.FULL,WheelLabelMode.ORIGINAL_NUMBERS -> segments[index].label
        WheelLabelMode.ORIGINAL_PREFIXES -> checkNotNull(prefixes[index])
        WheelLabelMode.SLOT_REFERENCES -> { require(index in segments.indices);(index+1).toString().padStart(2,'0') }
    }
    fun reference(index: Int): String?=when(mode) {
        WheelLabelMode.SLOT_REFERENCES -> "Casilla "+code(index)
        WheelLabelMode.ORIGINAL_PREFIXES -> "Código "+code(index)
        else -> null
    }
    fun legend(index: Int): String=reference(index)?.let { it+" — "+segments[index].label }
        ?: "Casilla "+(index+1).toString().padStart(2,'0')+" — "+segments[index].label
    val description get()=when(mode) {
        WheelLabelMode.SLOT_REFERENCES -> "Ruleta de "+segments.size+" casillas. Los códigos de casilla corresponden a la lista del escenario."
        WheelLabelMode.ORIGINAL_PREFIXES -> "Ruleta de "+segments.size+" casillas. Consulta los códigos y nombres en la lista."
        else -> "Ruleta de "+segments.size+" casillas."
    }
}

/** Conservative centered fit for face, rim, depth, pointer housing and shadow.
 * Extents include maximum cinematic zoom. Geometry does not affect selection.
 */
object WheelViewport {
    fun radius(width: Float,height: Float,tilt: Float,zoom: Float): Float {
        require(width.isFinite() && height.isFinite() && width>0 && height>0 && zoom.isFinite() && zoom in 1f..1.08f)
        val camera=WheelProjection(tilt)
        var x=1.16f
        var y=1.25f
        for(xx in listOf(-.98f,.98f)) for(yy in listOf(-.98f,.98f)) for(z in listOf(0f,-.20f)) {
            val p=camera.project(xx,yy,z);x=max(x,abs(p.x));y=max(y,abs(p.y))
        }
        for(xx in listOf(-.16f,.16f)) for(yy in listOf(-1.19f,-.75f)) {
            val p=camera.project(xx,yy);x=max(x,abs(p.x));y=max(y,abs(p.y))
        }
        return min(width/(2*x),height/(2*y))*.98f/zoom
    }
    fun pointerFlex(rotation: Float,count: Int,moving: Boolean,reducedMotion: Boolean): Float {
        require(count in 2..60 && rotation.isFinite())
        if(!moving || reducedMotion) return 0f
        val step=360f/count
        val fraction=((rotation%step)+step)%step/step
        return sin(fraction*PI.toFloat())*min(10f,step*.35f)
    }
}

/** Viewport rules are in dp, independent of wheel choice. Keep a usable scroll area in narrow layouts. */
object StageViewport {
    fun wide(width: Float,height: Float,fontScale: Float): Boolean {
        require(width>0 && height>0 && fontScale>0 && width.isFinite() && height.isFinite() && fontScale.isFinite())
        return width/height>=1.15f && width>=if(fontScale>=1.4f) 600f else 440f
    }
    fun panelFraction(height: Float,fontScale: Float): Float {
        require(height>0 && fontScale>0 && height.isFinite() && fontScale.isFinite())
        return (if(fontScale>=1.4f) .64f else if(height<520f) .62f else .54f)
    }
}
