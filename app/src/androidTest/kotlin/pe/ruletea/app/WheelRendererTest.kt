package pe.ruletea.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.WheelEngine
import pe.ruletea.engine.WheelViewport
import pe.ruletea.engine.CinematicCue

@RunWith(AndroidJUnit4::class)
class WheelRendererTest {
    @Test fun rendererDrawsEveryCameraAndFinishWithoutChangingSelection() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val base=ShowStore.newEvent()
        val target=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(target)
        try {
            for(count in listOf(2,26,40,50,60)) for(camera in CameraView.entries) for(finish in WheelFinish.entries) {
                val settings=base.copy(cameraView=camera,finish=finish,graphics=GraphicsProfile.ECO,
                    wheel=base.wheel.copy(segments=List(count) { base.wheel.segments[it%base.wheel.segments.size] }))
                val texture=createWheelBitmap(settings,384,ImageAssets(context))
                try {
                    val renderer=WheelRenderer(settings,texture,256f,256f,180f)
                    val chosen=count-1
                    val angle=WheelEngine.targetAngle(0f,count,chosen)
                    target.eraseColor(Color.TRANSPARENT)
                    renderer.draw(canvas,angle,chosen,false)
                    assertEquals(chosen,WheelEngine.indexAtPointer(angle,count))
                    assertTrue(Color.alpha(target.getPixel(256,256))>0)
                    assertEquals(Color.TRANSPARENT,target.getPixel(0,0))
                    renderer.draw(canvas,angle-1f,null,true)
                    assertEquals(1,canvas.saveCount)
                } finally { texture.recycle() }
            }
        } finally { target.recycle() }
    }
    @Test fun smallViewportIncludesPointerShadowAndZoomAcrossCameras() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val base=ShowStore.newEvent()
        val target=Bitmap.createBitmap(320,220,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(target)
        try {
            for(camera in CameraView.entries) {
                val settings=base.copy(cameraView=camera,graphics=GraphicsProfile.STANDARD,
                    wheel=base.wheel.copy(segments=List(60){base.wheel.segments[it%base.wheel.segments.size]}))
                val texture=createWheelBitmap(settings,384,ImageAssets(context))
                try {
                    val radius=WheelViewport.radius(320f,220f,camera.tilt,1.08f)
                    val renderer=WheelRenderer(settings,texture,160f,110f,radius)
                    val angle=WheelEngine.targetAngle(0f,60,59)
                    target.eraseColor(Color.TRANSPARENT)
                    renderer.draw(canvas,angle,59,false,CinematicCue(zoom=1.08f,light=1f))
                    assertEquals(59,WheelEngine.indexAtPointer(angle,60))
                    assertTrue(Color.alpha(target.getPixel(160,110))>0)
                    for(x in 0 until target.width) {
                        assertEquals(Color.TRANSPARENT,target.getPixel(x,0))
                        assertEquals(Color.TRANSPARENT,target.getPixel(x,target.height-1))
                    }
                    for(y in 0 until target.height) {
                        assertEquals(Color.TRANSPARENT,target.getPixel(0,y))
                        assertEquals(Color.TRANSPARENT,target.getPixel(target.width-1,y))
                    }
                    assertEquals(1,canvas.saveCount)
                } finally { texture.recycle() }
            }
        } finally { target.recycle() }
    }

    @Test fun segmentAndStageTextPalettesHaveHighNominalContrast() {
        for(theme in StageTheme.entries) {
            assertTrue(StudioContrast.ratio(theme.accent,theme.dark)>=4.5)
            assertTrue(StudioContrast.ratio(theme.accent,0xFF121923)>=4.5)
            assertTrue(StudioContrast.ratio(theme.accent,0xFF30200C)>=4.5)
            theme.colors.forEach { color -> assertTrue(StudioContrast.ratio(color,StudioContrast.ink(color))>=4.5) }
        }
    }
}
