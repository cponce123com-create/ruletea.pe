package pe.ruletea.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import pe.ruletea.engine.CinematicCue
import pe.ruletea.engine.WheelProjection
import pe.ruletea.engine.WheelViewport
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
    private data class Side(val path: Path,val color: Int,val bevel: Path,val bevelColor: Int,val back: Path,val backColor: Int)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val face=Matrix()
    private val unitRect=RectF(-1f,-1f,1f,1f)
    private val outline=RectF(-0.84f,-0.84f,0.84f,0.84f)
    private val shadow=RectF(-1.12f,-1.04f,1.16f,1.25f)
    private val shadowShader=RadialGradient(0.02f,0.09f,1.13f,intArrayOf(0x65000000,0x38000000,0x00000000),floatArrayOf(0f,0.78f,1f),Shader.TileMode.CLAMP)
    private val pointerPivot=-1.105f
    private val pointer=Path().apply {
        moveTo(-0.065f,pointerPivot);quadTo(-0.085f,-1.045f,-0.052f,-0.975f)
        lineTo(0f,-0.83f);lineTo(0.052f,-0.975f);quadTo(0.085f,-1.045f,0.065f,pointerPivot);close()
    }
    private val pointerMount=RectF(-0.105f,-1.165f,0.105f,-1.055f)
    private val pointerShader=LinearGradient(-0.075f,pointerPivot,0.075f,-0.83f,
        intArrayOf(settings.finish.sideDark.toInt(),Color.WHITE,settings.theme.accent.toInt(),settings.finish.sideLight.toInt()),null,Shader.TileMode.CLAMP)
    private val mountShader=LinearGradient(0f,-1.165f,0f,-1.055f,
        intArrayOf(settings.finish.sideLight.toInt(),settings.finish.sideDark.toInt()),null,Shader.TileMode.CLAMP)
    private val glass=LinearGradient(-0.7f,-0.97f,0.7f,0.97f,intArrayOf(0x12FFFFFF,0x00FFFFFF,0x12000000),null,Shader.TileMode.CLAMP)
    private val rimReflection=SweepGradient(0f,0f,intArrayOf(0x00FFFFFF,0x00FFFFFF,0xB8FFFFFF.toInt(),0x00FFFFFF,0x00FFFFFF),floatArrayOf(0f,.32f,.42f,.52f,1f))
    private val rimTrack=RectF(-.938f,-.938f,.938f,.938f)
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
                fun band(front: Float,rear: Float): Path {
                    val p0=camera.rim(a,z=front);val p1=camera.rim(b,z=front)
                    val p2=camera.rim(b,z=rear);val p3=camera.rim(a,z=rear)
                    return Path().apply {
                        moveTo(p0.x,p0.y);lineTo(p1.x,p1.y);lineTo(p2.x,p2.y);lineTo(p3.x,p3.y);close()
                    }
                }
                val light=(0.20f+0.70f*((cos((mid-55f)*PI/180.0).toFloat()+1f)/2f)).coerceIn(0f,1f)
                val dark=settings.finish.sideDark.toInt()
                val metal=settings.finish.sideLight.toInt()
                Side(band(-0.035f,-0.17f),mix(dark,metal,light*0.72f),
                    band(0f,-0.035f),mix(dark,metal,(light+0.30f).coerceAtMost(1f)),
                    band(-0.17f,-0.20f),mix(dark,metal,light*0.30f))
            }
        }
    }

    fun draw(canvas: Canvas, angle: Float, selected: Int?, moving: Boolean,cue: CinematicCue=CinematicCue()) {
        val step=360f/settings.wheel.segments.size
        val rotation=angle%360f
        canvas.save()
        canvas.translate(centerX,centerY)
        val zoom=if(settings.effects && !settings.reducedMotion && settings.graphics!=GraphicsProfile.ECO) cue.zoom.coerceIn(1f,1.08f) else 1f
        canvas.scale(radius*zoom,radius*zoom)
        paint.style=Paint.Style.FILL
        paint.shader=null
        paint.color=Color.WHITE
        paint.shader=shadowShader
        canvas.drawOval(shadow,paint)
        paint.shader=null
        sides.forEach { side ->
            paint.color=side.backColor;canvas.drawPath(side.back,paint)
            paint.color=side.color;canvas.drawPath(side.path,paint)
            paint.color=side.bevelColor;canvas.drawPath(side.bevel,paint)
        }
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
        if(settings.effects && !settings.reducedMotion && settings.graphics!=GraphicsProfile.ECO && cue.light>0f) {
            canvas.save()
            canvas.rotate(cue.sweep*270f-100f)
            paint.color=Color.WHITE;paint.shader=rimReflection;paint.alpha=(cue.light*205f).toInt().coerceIn(0,255)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=.036f
            canvas.drawOval(rimTrack,paint)
            paint.shader=null;paint.alpha=255;paint.style=Paint.Style.FILL
            canvas.restore()
        }
        selected?.takeIf { it in settings.wheel.segments.indices }?.let { index ->
            paint.color=Color.WHITE
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=0.023f
            canvas.drawArc(outline,-90f+index*step+rotation,step,false,paint)
            paint.style=Paint.Style.FILL
        }
        val flex=WheelViewport.pointerFlex(rotation,settings.wheel.segments.size,moving,settings.reducedMotion)
        // Fixed housing and flexible lever; the resting tip remains at local twelve o'clock.
        paint.color=Color.WHITE
        paint.shader=mountShader
        canvas.drawRoundRect(pointerMount,0.025f,0.025f,paint)
        paint.shader=null
        canvas.save()
        canvas.rotate(flex,0f,pointerPivot)
        canvas.save()
        canvas.translate(0.014f,0.015f)
        paint.color=0x88000000.toInt()
        canvas.drawPath(pointer,paint)
        canvas.restore()
        paint.color=Color.WHITE
        paint.shader=pointerShader
        canvas.drawPath(pointer,paint)
        paint.shader=null
        paint.color=settings.finish.sideDark.toInt()
        canvas.drawCircle(0f,pointerPivot,0.027f,paint)
        paint.color=settings.finish.sideLight.toInt()
        canvas.drawCircle(-0.005f,pointerPivot-0.006f,0.014f,paint)
        canvas.restore()
        canvas.restore()
        canvas.restore()
    }

    private fun mix(a: Int,b: Int,t: Float): Int {
        fun channel(x: Int,y: Int)=(x+(y-x)*t).roundToInt().coerceIn(0,255)
        return Color.rgb(channel(Color.red(a),Color.red(b)),channel(Color.green(a),Color.green(b)),channel(Color.blue(a),Color.blue(b)))
    }
}
