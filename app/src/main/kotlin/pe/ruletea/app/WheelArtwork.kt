package pe.ruletea.app

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.SweepGradient
import android.graphics.Shader
import android.graphics.RectF
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.*

/** The static wheel surface is rasterized only when its size or configuration changes. */
@Composable
internal fun WheelArtwork(settings: ShowSettings, angle: ()->Float, moving: ()->Boolean, modifier: Modifier, selected: ()->Int?={null}) {
    val context=LocalContext.current
    val assets=remember(context) { ImageAssets(context) }
    Box(modifier.drawWithCache {
        val diameter=(min(size.width,size.height)*0.80f).roundToInt().coerceAtLeast(1)
        val bitmap=createWheelBitmap(settings,diameter.coerceAtMost(settings.graphics.textureLimit),assets)
        val renderer=WheelRenderer(settings,bitmap,size.width/2,size.height/2,diameter/2f)
        onDrawBehind { drawIntoCanvas { renderer.draw(it.nativeCanvas,angle(),selected(),moving()) } }
    })
}

internal fun createWheelBitmap(settings: ShowSettings, diameter: Int, assets: ImageAssets): Bitmap {
    val bitmap=Bitmap.createBitmap(diameter,diameter,Bitmap.Config.ARGB_8888)
    val canvas=NativeCanvas(bitmap)
    val c=diameter/2f
    val r=c*0.97f
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    fun circle(radius: Float,color: Int) { paint.shader=null;paint.color=color;canvas.drawCircle(c,c,radius,paint) }
    paint.shader=SweepGradient(c,c,settings.finish.rim.map { it.toInt() }.toIntArray(),null)
    canvas.drawCircle(c,c,r,paint)
    paint.shader=null
    val inner=r*0.88f
    val box=RectF(c-inner,c-inner,c+inner,c+inner)
    val step=360f/settings.wheel.segments.size
    settings.wheel.segments.forEachIndexed { i,segment ->
        val start=-90f+i*step
        paint.color=segment.color.toInt()
        canvas.drawArc(box,start,step,true,paint)
        val rad=start*PI/180.0
        paint.color=0xFFF6D998.toInt()
        paint.strokeWidth=max(1f,r*0.007f)
        canvas.drawLine(c,c,c+inner*cos(rad).toFloat(),c+inner*sin(rad).toFloat(),paint)
        canvas.save()
        canvas.rotate(start+step/2,c,c)
        paint.color=android.graphics.Color.WHITE
        paint.textAlign=Paint.Align.RIGHT
        paint.isFakeBoldText=true
        paint.textSize=min(r*0.115f,r*0.49f*step*PI.toFloat()/180f)
        val thumbnail=if(step>=10f) assets.load(segment.imageId,small=true) else null
        val available=if(thumbnail!=null) r*0.30f else r*0.57f
        if(paint.measureText(segment.label)>available) paint.textSize*=available/paint.measureText(segment.label)
        paint.setShadowLayer(1.5f,0f,1f,android.graphics.Color.BLACK)
        canvas.drawText(segment.label,c+inner*0.93f,c-(paint.ascent()+paint.descent())/2,paint)
        paint.clearShadowLayer()
        if(thumbnail!=null) {
            val edge=min(r*0.17f,r*0.40f*step*PI.toFloat()/180f)
            val x=c+r*0.43f
            val ratio=edge/max(thumbnail.width,thumbnail.height)
            val width=thumbnail.width*ratio; val height=thumbnail.height*ratio
            paint.isFilterBitmap=true
            canvas.drawBitmap(thumbnail,null,RectF(x-width/2,c-height/2,x+width/2,c+height/2),paint)
            thumbnail.recycle()
        }
        canvas.restore()
    }
    paint.shader=RadialGradient(c,c,inner,intArrayOf(0x66000000,0x00FFFFFF,0x33000000),floatArrayOf(0f,0.68f,1f),Shader.TileMode.CLAMP)
    canvas.drawCircle(c,c,inner,paint)
    paint.shader=null
    repeat(settings.wheel.segments.size) { i ->
        val a=2*PI*i/settings.wheel.segments.size-PI/2
        paint.color=0xFFFFEBC2.toInt()
        canvas.drawCircle(c+r*0.94f*cos(a).toFloat(),c+r*0.94f*sin(a).toFloat(),r*0.017f,paint)
    }
    circle(r*0.29f,settings.finish.sideDark.toInt())
    circle(r*0.265f,settings.theme.accent.toInt())
    paint.shader=RadialGradient(c-r*0.08f,c-r*0.08f,r*0.4f,settings.theme.light.toInt(),settings.theme.dark.toInt(),Shader.TileMode.CLAMP)
    canvas.drawCircle(c,c,r*0.235f,paint)
    paint.shader=null
    paint.color=settings.theme.accent.toInt()
    paint.textAlign=Paint.Align.CENTER
    paint.textSize=r*0.073f
    canvas.drawText("RULETEA",c,c+paint.textSize*0.35f,paint)
    return bitmap
}
