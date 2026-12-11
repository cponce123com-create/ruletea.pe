package pe.ruletea.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.RectF
import pe.ruletea.engine.CinematicCue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

/** Static cached geometry shared by the Compose and external Canvas presentations. */
internal class StageBackdropRenderer(private val settings: ShowSettings,private val w: Float,private val h: Float) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val accent=settings.theme.accent.toInt()
    private val themeLight=settings.theme.light.toInt()
    private val base=RadialGradient(w*0.35f,h*0.45f,maxOf(w,h)*0.78f,
        intArrayOf(themeLight,settings.theme.dark.toInt(),0xFF080C12.toInt()),floatArrayOf(0f,0.66f,1f),Shader.TileMode.CLAMP)
    private val beams=List(5) { i ->
        val x=w*(i+0.5f)/5
        Path().apply { moveTo(x,0f);lineTo(x-w*0.15f,h);lineTo(x+w*0.17f,h);close() }
    }
    private val beam=LinearGradient(0f,0f,0f,h,alpha(accent,23),Color.TRANSPARENT,Shader.TileMode.CLAMP)
    private val unit=minOf(w,h)
    private val spotlight=RadialGradient(0f,0f,unit*.78f,intArrayOf(alpha(accent,100),alpha(accent,28),Color.TRANSPARENT),floatArrayOf(0f,.45f,1f),Shader.TileMode.CLAMP)
    private val marks=List(28) { i -> (w*((i*71%101)/101f)) to (h*((i*43%97)/97f)) }
    private val petals=List(12) { i ->
        val x=if(i%2==0) w*0.035f else w*0.965f
        val y=h*(0.05f+(i/2)*0.18f)
        RectF(x-unit*.065f,y-unit*.026f,x+unit*.065f,y+unit*.026f)
    }
    private val waves=List(4) { i ->
        val y=h*(0.75f+i*0.07f)
        Path().apply {
            moveTo(0f,y)
            cubicTo(w*.24f,y-h*.11f,w*.48f,y+h*.11f,w*.72f,y)
            quadTo(w*.86f,y-h*.06f,w,y)
        }
    }
    private val border=RectF(w*.018f,h*.022f,w*.982f,h*.978f)
    private fun alpha(color: Int,value: Int)=(color and 0x00FFFFFF) or (value.coerceIn(0,255) shl 24)

    fun draw(canvas: Canvas,cue: CinematicCue=CinematicCue()) {
        paint.style=Paint.Style.FILL;paint.color=Color.WHITE;paint.shader=base
        canvas.drawRect(0f,0f,w,h,paint)
        paint.shader=null
        if(!settings.effects || settings.backdrop==StageBackground.CLEAN) return
        if(cue.light>0f && settings.graphics!=GraphicsProfile.ECO) {
            canvas.save();canvas.translate(w*(.20f+.60f*cue.sweep),h*.38f)
            paint.color=Color.WHITE;paint.shader=spotlight;paint.alpha=(cue.light*190f).toInt().coerceIn(0,255)
            canvas.drawCircle(0f,0f,unit*.78f,paint)
            paint.shader=null;paint.alpha=255;canvas.restore()
        }
        paint.color=Color.WHITE;paint.shader=beam
        beams.forEach { canvas.drawPath(it,paint) }
        paint.shader=null
        paint.color=alpha(accent,45)
        if(settings.backdrop==StageBackground.THEMED) {
            when(settings.theme) {
                StageTheme.CHRISTMAS -> {
                    paint.strokeWidth=(unit*.004f).coerceAtLeast(1f)
                    marks.forEachIndexed { i,(x,y) ->
                        val r=unit*(.007f+(i%3)*.003f)
                        canvas.drawLine(x-r,y,x+r,y,paint);canvas.drawLine(x,y-r,x,y+r,paint)
                        canvas.drawLine(x-r*.65f,y-r*.65f,x+r*.65f,y+r*.65f,paint)
                    }
                }
                StageTheme.FOREST -> petals.forEachIndexed { i,rect ->
                    canvas.save();canvas.rotate(if(i%2==0) 35f else -35f,rect.centerX(),rect.centerY())
                    canvas.drawOval(rect,paint);canvas.restore()
                }
                StageTheme.OCEAN -> {
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=unit*.008f
                    waves.forEach { canvas.drawPath(it,paint) };paint.style=Paint.Style.FILL
                }
                StageTheme.GOLD -> {
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=unit*.0025f
                    canvas.drawRoundRect(border,unit*.04f,unit*.04f,paint)
                    paint.style=Paint.Style.FILL
                    marks.forEachIndexed { i,(x,y)->if(i%3==0) canvas.drawCircle(x,y,unit*.005f,paint) }
                }
                StageTheme.FESTIVAL -> marks.forEachIndexed { i,(x,y) ->
                    paint.color=alpha(settings.theme.colors[i%settings.theme.colors.size].toInt(),68)
                    canvas.drawCircle(x,y,unit*(.006f+(i%4)*.004f),paint)
                }
            }
        }
    }
}

@Composable
internal fun StageBackdrop(settings: ShowSettings,cue: ()->CinematicCue={CinematicCue()}) {
    val latestCue by rememberUpdatedState(cue)
    val artwork=remember(settings) {
        Modifier.fillMaxSize().drawWithCache {
            val renderer=if(size.width>0f && size.height>0f) StageBackdropRenderer(settings,size.width,size.height) else null
            onDrawBehind { drawIntoCanvas { renderer?.draw(it.nativeCanvas,latestCue()) } }
        }
    }
    androidx.compose.foundation.layout.Box(artwork)
}
