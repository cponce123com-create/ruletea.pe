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

@RunWith(AndroidJUnit4::class)
class WheelRendererTest {
    @Test fun rendererDrawsEveryCameraAndFinishWithoutChangingSelection() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val base=ShowStore.newEvent()
        val target=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(target)
        try {
            for(count in listOf(2,24,60)) for(camera in CameraView.entries) for(finish in WheelFinish.entries) {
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
}
