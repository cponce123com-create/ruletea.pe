package pe.ruletea.app

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.sin

internal class StageCelebrationRenderer(private val settings: ShowSettings) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val count=when(settings.graphics) {
        GraphicsProfile.ECO -> 20
        GraphicsProfile.STANDARD -> 44
        GraphicsProfile.DETAIL -> 64
    }
    private val colors=(settings.theme.colors+settings.theme.accent).map { it.toInt() }.toIntArray()
    fun draw(canvas: Canvas,w: Float,h: Float,progress: Float) {
        if(!settings.effects || settings.reducedMotion || progress !in 0f..1f || w<=0f || h<=0f) return
        val p=progress
        val opacity=(sin(p*Math.PI).toFloat()*185f).toInt().coerceIn(0,185)
        if(opacity==0) return
        val unit=minOf(w,h)
        for(i in 0 until count) {
            val lane=(i*37%89)/89f
            val x=w*(if(i%2==0) .94f+lane*.04f else .02f+lane*.04f)
            val speed=.55f+(i%7)*.07f
            val y=h*((p*speed+(i*19%97)/97f)%1f)
            val edge=unit*(.004f+(i%3)*.0015f)
            paint.color=colors[i%colors.size];paint.alpha=opacity
            canvas.save();canvas.rotate(i*41f+p*210f,x,y)
            if(i%5==0) canvas.drawCircle(x,y,edge*.60f,paint)
            else canvas.drawRect(x-edge,y-edge*.48f,x+edge,y+edge*.48f,paint)
            canvas.restore()
        }
        paint.alpha=255
    }
}
@Composable
internal fun StageCelebration(settings: ShowSettings,progress: ()->Float) {
    val latestProgress by rememberUpdatedState(progress)
    val artwork=remember(settings) {
        Modifier.fillMaxSize().drawWithCache {
            val renderer=StageCelebrationRenderer(settings)
            onDrawBehind { drawIntoCanvas { renderer.draw(it.nativeCanvas,size.width,size.height,latestProgress()) } }
        }
    }
    Box(artwork)
}
