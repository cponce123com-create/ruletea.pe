package pe.ruletea.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.ByteArrayOutputStream

class ImageOrientationTest {
    @Test fun eightExifOrientationsPreserveAndTransformCorners() {
        val source=Bitmap.createBitmap(3,2,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLACK)
        source.setPixel(0,0,Color.RED);source.setPixel(2,0,Color.GREEN)
        source.setPixel(0,1,Color.BLUE);source.setPixel(2,1,Color.YELLOW)
        val r=Color.RED;val g=Color.GREEN;val b=Color.BLUE;val y=Color.YELLOW
        val corners=listOf(listOf(r,g,b,y),listOf(g,r,y,b),listOf(y,b,g,r),listOf(b,y,r,g),
            listOf(r,b,g,y),listOf(b,r,y,g),listOf(y,g,b,r),listOf(g,y,r,b))
        try {
            for(orientation in 1..8) {
                val result=orientThumbnail(source,orientation)
                try {
                    assertEquals(if(orientation>=5) 2 else 3,result.width)
                    assertEquals(if(orientation>=5) 3 else 2,result.height)
                    assertEquals(corners[orientation-1],listOf(result.getPixel(0,0),result.getPixel(result.width-1,0),
                        result.getPixel(0,result.height-1),result.getPixel(result.width-1,result.height-1)))
                } finally { if(result!==source) result.recycle() }
            }
        } finally { source.recycle() }
    }
    @Test fun importReadsActualJpegExifAndProducesPngWithoutOrientationMetadata() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val file=File.createTempFile("exif-test",".jpg",context.cacheDir)
        val source=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888)
        try {
            source.eraseColor(Color.RED)
            file.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.JPEG,95,it)) }
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }
            val png=normalizeThumbnail(file.readBytes())
            val bitmap=BitmapFactory.decodeByteArray(png,0,png.size)
            try { assertEquals(40,bitmap.width);assertEquals(80,bitmap.height) } finally { bitmap.recycle() }
            val plain=ByteArrayOutputStream().also { source.compress(Bitmap.CompressFormat.PNG,100,it) }.toByteArray()
            val normal=normalizeThumbnail(plain)
            val unchanged=BitmapFactory.decodeByteArray(normal,0,normal.size)
            try { assertEquals(80,unchanged.width);assertEquals(40,unchanged.height) } finally { unchanged.recycle() }
        } finally { source.recycle();file.delete() }
    }
}
