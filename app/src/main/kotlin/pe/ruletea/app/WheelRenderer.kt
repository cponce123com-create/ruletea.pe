package pe.ruletea.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import pe.ruletea.engine.WheelProjection
import kotlin.math.*

/** Projected 3D cylinder with a textured front plane. Shared by both displays.
 * Rendering is via Android Canvas, not OpenGL. Geometry is cached per size/profile.
 */
internal class WheelRenderer(
    private val settings: ShowSettings,
    private val bitmap: Bitmap,
    private val centerX: Float,
    private val centerY: Float,
    private val radius: Float
) {
    private data class Side(val path: Path,val color: Int)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val face=Matrix()
    private val unitRect=RectF(-1f,-1f,1f,1f)
    private val outline=RectF(-0.84f,-0.84f,0.84f,0.84f)
    private val shadow=RectF(-1.04f,-0.96f,1.08f,1.12f)
    private val pointer=Path().apply {
        moveTo(-0.075f,-1.09f);lineTo(0.075f,-1.09f);lineTo(0f,-0.83f);close()
    }
    private val pointerShader=LinearGradient(0f,-1.09f,0f,-0.83f,
        intArrayOf(Color.WHITE,settings.theme.accent.toInt(),settings.finish.sideDark.toInt()),null,Shader.TileMode.CLAMP)
    private val glass=LinearGradient(0f,-0.97f,0f,0.97f,intArrayOf(0x18FFFFFF,0x00FFFFFF,0x15000000),null,Shader.TileMode.CLAMP)
    private val sides: List<Side>

    init {
        require(radius.isFinite() && radius>0f)
        val camera=WheelProjection(settings.cameraView.tilt)
        val src=floatArrayOf(-1f,-1f,1f,-1f,1f,1f,-1f,1f)
        val dst=FloatArray(8)
        for(i in 0..3) {
            val p=camera.project(src[i*2],src[i*2+1])
            dst[i*2]=p.x;dst[i*2+1]=p.y
        }
        check(face.setPolyToPoly(src,0,dst,0,4))
        val count=settings.graphics.sides
        sides=(0 until count).mapNotNull { i ->
            val a=360f*i/count
            val b=360f*(i+1)/count
            val mid=(a+b)/2
            if(!camera.sideVisible(mid)) null else {
                val p0=camera.rim(a)
                val p1=camera.rim(b)
                val p2=camera.rim(b,z=-0.20f)
                val p3=camera.rim(a,z=-0.20f)
                val path=Path().apply {
                    moveTo(p0.x,p0.y);lineTo(p1.x,p1.y);lineTo(p2.x,p2.y);lineTo(p3.x,p3.y);close()
                }
                val light=(0.23f+0.72f*((cos((mid-55f)*PI/180.0).toFloat()+1f)/2f)).coerceIn(0f,1f)
                Side(path,mix(settings.finish.sideDark.toInt(),settings.finish.sideLight.toInt(),light))
            }
        }
    }

    fun draw(canvas: Canvas, angle: Float, selected: Int?, moving: Boolean) {
        val step=360f/settings.wheel.segments.size
        val rotation=angle%360f
        canvas.save()
        canvas.translate(centerX,centerY)
        canvas.scale(radius,radius)
        paint.style=Paint.Style.FILL
        paint.shader=null
        paint.color=0x50000000
        canvas.drawOval(shadow,paint)
        sides.forEach { side -> paint.color=side.color;canvas.drawPath(side.path,paint) }
        canvas.save()
        canvas.concat(face)
        canvas.save()
        canvas.rotate(rotation)
        paint.color=Color.WHITE
        canvas.drawBitmap(bitmap,null,unitRect,paint)
        canvas.restore()
        if(settings.effects) {
            paint.shader=glass
            canvas.drawCircle(0f,0f,0.965f,paint)
            paint.shader=null
        }
        selected?.takeIf { it in settings.wheel.segments.indices }?.let { index ->
            paint.color=Color.WHITE
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=0.023f
            canvas.drawArc(outline,-90f+index*step+rotation,step,false,paint)
            paint.style=Paint.Style.FILL
        }
        val fraction=((rotation%step)+step)%step/step
        val flex=if(moving && !settings.reducedMotion) sin(fraction*PI.toFloat())*10f else 0f
        canvas.rotate(flex,0f,-1.09f)
        paint.shader=pointerShader
        canvas.drawPath(pointer,paint)
        paint.shader=null
        canvas.restore()
        canvas.restore()
    }

    private fun mix(a: Int,b: Int,t: Float): Int {
        fun channel(x: Int,y: Int)=(x+(y-x)*t).roundToInt().coerceIn(0,255)
        return Color.rgb(channel(Color.red(a),Color.red(b)),channel(Color.green(a),Color.green(b)),channel(Color.blue(a),Color.blue(b)))
    }
}
