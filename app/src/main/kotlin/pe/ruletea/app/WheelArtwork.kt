package pe.ruletea.app

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.SweepGradient
import android.graphics.Shader
import android.graphics.RectF
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import pe.ruletea.engine.CinematicCue
import pe.ruletea.engine.WheelFace
import pe.ruletea.engine.WheelViewport
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

/** Cache key contains only texture inputs; wheel position is read by the draw phase. */
@Composable
internal fun WheelArtwork(
    settings: ShowSettings, angle: ()->Float, moving: ()->Boolean, modifier: Modifier,
    selected: ()->Int?={null}, onReady: (Boolean)->Unit={},cue: ()->CinematicCue={CinematicCue()}
) {
    val context=LocalContext.current.applicationContext
    var dimensions by remember { mutableStateOf(IntSize.Zero) }
    val face=remember(settings.wheel.segments) { WheelFace(settings.wheel.segments) }
    val zoom=if(settings.effects && !settings.reducedMotion && settings.graphics!=GraphicsProfile.ECO && settings.cameraView==CameraView.CINEMA) 1.08f else 1f
    val diameter=if(dimensions.width>0 && dimensions.height>0) (2*WheelViewport.radius(dimensions.width.toFloat(),dimensions.height.toFloat(),settings.cameraView.tilt,zoom)).roundToInt().coerceAtLeast(1) else 1
    val textureKey=remember(settings.wheel.segments,settings.theme,settings.finish,settings.graphics,diameter) {
        StageAssets.wheelKey(settings,diameter)
    }
    val prepared by key(textureKey,dimensions==IntSize.Zero) {
        produceState<Result<Bitmap>?>(null) {
            if(dimensions.width>0 && dimensions.height>0) {
                value=withContext(Dispatchers.IO) {
                    try { Result.success(StageAssets.wheel(context,settings,textureKey)) }
                    catch(e: kotlinx.coroutines.CancellationException) { throw e }
                    catch(e: Exception) { Result.failure(e) }
                }
            }
        }
    }
    val bitmap=prepared?.getOrNull()
    val callback by rememberUpdatedState(onReady)
    val latestAngle by rememberUpdatedState(angle)
    val latestMoving by rememberUpdatedState(moving)
    val latestSelected by rememberUpdatedState(selected)
    val latestCue by rememberUpdatedState(cue)
    LaunchedEffect(bitmap) { callback(bitmap!=null) }
    Box(modifier.onSizeChanged { dimensions=it }.semantics { contentDescription=face.description },contentAlignment=Alignment.Center) {
        if(bitmap==null) {
            if(prepared?.isFailure==true) Text("No se pudo preparar la ruleta. Vuelve al administrador y revisa las imágenes o la calidad gráfica.")
            else CircularProgressIndicator()
        } else {
            val artwork=remember(settings,bitmap,zoom) {
                Modifier.fillMaxSize().drawWithCache {
                    val radius=WheelViewport.radius(size.width.coerceAtLeast(1f),size.height.coerceAtLeast(1f),settings.cameraView.tilt,zoom)
                    val renderer=WheelRenderer(settings,bitmap,size.width/2,size.height/2,radius)
                    onDrawBehind { drawIntoCanvas { renderer.draw(it.nativeCanvas,latestAngle(),latestSelected(),latestMoving(),latestCue()) } }
                }
            }
            Box(artwork)
        }
    }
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
    // Concentric metal lip and machined rim. Keep the segment plane's exact radius/angles.
    paint.style=Paint.Style.STROKE
    paint.strokeWidth=max(1f,r*0.018f)
    paint.color=settings.finish.sideLight.toInt()
    canvas.drawCircle(c,c,r*0.983f,paint)
    paint.strokeWidth=max(1f,r*0.012f)
    paint.color=settings.finish.sideDark.toInt()
    canvas.drawCircle(c,c,r*0.902f,paint)
    paint.style=Paint.Style.FILL
    val inner=r*0.88f
    val box=RectF(c-inner,c-inner,c+inner,c+inner)
    val face=WheelFace(settings.wheel.segments)
    val step=360f/settings.wheel.segments.size
    settings.wheel.segments.forEachIndexed { i,segment ->
        val start=-90f+i*step
        paint.color=segment.color.toInt()
        canvas.drawArc(box,start,step,true,paint)
        val rad=start*PI/180.0
        paint.color=settings.finish.sideLight.toInt()
        paint.strokeWidth=max(1f,r*0.007f)
        canvas.drawLine(c,c,c+inner*cos(rad).toFloat(),c+inner*sin(rad).toFloat(),paint)
        canvas.save()
        canvas.rotate(start+step/2,c,c)
        val ink=StudioContrast.ink(segment.color).toInt()
        paint.color=ink
        paint.textAlign=Paint.Align.RIGHT
        paint.isFakeBoldText=true
        // Dense sectors use short radial codes at the outer face, where arc width is largest.
        val visible=face.code(i)
        paint.textSize=if(face.compact) min(r*.125f,r*.72f*step*PI.toFloat()/180f) else min(r*.115f,r*.49f*step*PI.toFloat()/180f)
        val thumbnail=if(!face.compact) StageAssets.photo(assets,segment.imageId,small=true) else null
        val available=if(face.compact) r*.40f else if(thumbnail!=null) r*.30f else r*.57f
        if(paint.measureText(visible)>available) paint.textSize*=available/paint.measureText(visible)
        paint.setShadowLayer(1.5f,0f,1f,if(ink==android.graphics.Color.BLACK) android.graphics.Color.WHITE else android.graphics.Color.BLACK)
        canvas.drawText(visible,c+inner*.95f,c-(paint.ascent()+paint.descent())/2,paint)
        paint.clearShadowLayer()
        if(thumbnail!=null) {
            val edge=min(r*0.17f,r*0.40f*step*PI.toFloat()/180f)
            val x=c+r*0.43f
            val ratio=edge/max(thumbnail.width,thumbnail.height)
            val width=thumbnail.width*ratio; val height=thumbnail.height*ratio
            paint.isFilterBitmap=true
            canvas.drawBitmap(thumbnail,null,RectF(x-width/2,c-height/2,x+width/2,c+height/2),paint)
        }
        canvas.restore()
    }
    paint.shader=RadialGradient(c,c,inner,intArrayOf(0x48000000,0x00FFFFFF,0x16000000),floatArrayOf(0f,0.68f,1f),Shader.TileMode.CLAMP)
    canvas.drawCircle(c,c,inner,paint)
    paint.shader=null
    repeat(settings.wheel.segments.size) { i ->
        val a=2*PI*i/settings.wheel.segments.size-PI/2
        val x=c+r*0.94f*cos(a).toFloat()
        val y=c+r*0.94f*sin(a).toFloat()
        val stud=r*0.016f
        paint.color=settings.finish.sideDark.toInt()
        canvas.drawCircle(x,y,stud*1.16f,paint)
        paint.color=settings.finish.sideLight.toInt()
        canvas.drawCircle(x,y,stud*0.85f,paint)
        paint.color=0xFFFDF3DB.toInt()
        canvas.drawCircle(x-stud*0.20f,y-stud*0.24f,stud*0.32f,paint)
    }
    circle(r*0.305f,0xAA101010.toInt())
    circle(r*0.29f,settings.finish.sideDark.toInt())
    paint.shader=SweepGradient(c,c,settings.finish.rim.map { it.toInt() }.toIntArray(),null)
    canvas.drawCircle(c,c,r*0.278f,paint)
    paint.shader=null
    circle(r*0.253f,settings.finish.sideDark.toInt())
    paint.shader=RadialGradient(c-r*0.08f,c-r*0.08f,r*0.4f,settings.theme.light.toInt(),settings.theme.dark.toInt(),Shader.TileMode.CLAMP)
    canvas.drawCircle(c,c,r*0.235f,paint)
    paint.shader=null
    paint.color=settings.theme.accent.toInt()
    paint.textAlign=Paint.Align.CENTER
    paint.textSize=r*0.073f
    canvas.drawText("RULETEA",c,c+paint.textSize*0.35f,paint)
    return bitmap
}
