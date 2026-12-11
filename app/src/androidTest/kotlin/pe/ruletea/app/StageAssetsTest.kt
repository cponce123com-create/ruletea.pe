package pe.ruletea.app

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StageAssetsTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    @After fun clean() { StageAssets.clear() }
    @Test fun textureKeyIgnoresNonVisualSettingsAndSeparatesVisualChanges() {
        val settings=ShowStore.newEvent()
        val key=StageAssets.wheelKey(settings,750)
        assertEquals(key,StageAssets.wheelKey(settings.copy(sound=false,volume=0,wheel=settings.wheel.copy(title="Otra",durationSeconds=90)),750))
        assertNotEquals(key,StageAssets.wheelKey(settings.copy(theme=StageTheme.OCEAN),750))
        assertNotEquals(key,StageAssets.wheelKey(settings.copy(finish=WheelFinish.SILVER),750))
        assertNotEquals(key,StageAssets.wheelKey(settings.copy(wheel=settings.wheel.copy(segments=settings.wheel.segments.reversed())),750))
        assertTrue(StageAssets.wheelKey(settings.copy(graphics=GraphicsProfile.ECO),2000).pixels<=640)
    }
    @Test fun cacheReusesTextureAndEvictsWithoutRecyclingActiveBitmaps() {
        StageAssets.clear()
        val initial=ShowStore.newEvent().copy(graphics=GraphicsProfile.DETAIL)
        val settings=initial.copy(wheel=initial.wheel.copy(segments=List(60) { initial.wheel.segments[it%12] }))
        val key=StageAssets.wheelKey(settings,1400)
        val started=SystemClock.elapsedRealtimeNanos()
        val first=StageAssets.wheel(context,settings,key)
        val cold=SystemClock.elapsedRealtimeNanos()-started
        val warmStart=SystemClock.elapsedRealtimeNanos()
        assertSame(first,StageAssets.wheel(context,settings,key))
        val warm=SystemClock.elapsedRealtimeNanos()-warmStart
        StageTheme.entries.forEach { theme ->
            val changed=settings.copy(theme=theme)
            StageAssets.wheel(context,changed,StageAssets.wheelKey(changed,1400))
        }
        assertTrue(StageAssets.bytes().first<=24*1024*1024)
        assertTrue(StageAssets.bytes().second<=8*1024*1024)
        assertFalse(first.isRecycled)
        StageAssets.clear()
        assertEquals(0 to 0,StageAssets.bytes())
        assertFalse(first.isRecycled)
        Log.i("RuleteaPerf","texture_cold_ms="+cold/1_000_000+" texture_warm_ms="+warm/1_000_000)
    }
    @Test fun concurrentRequestsReuseOneTextureAndTrimDoesNotRecycle() {
        StageAssets.clear()
        val settings=ShowStore.newEvent().copy(graphics=GraphicsProfile.DETAIL)
        val key=StageAssets.wheelKey(settings,1200)
        val pool=java.util.concurrent.Executors.newFixedThreadPool(6)
        val start=java.util.concurrent.CountDownLatch(1)
        try {
            val tasks=List(12) { pool.submit<android.graphics.Bitmap> { start.await();StageAssets.wheel(context,settings,key) } }
            start.countDown()
            val bitmaps=tasks.map { it.get(30,java.util.concurrent.TimeUnit.SECONDS) }
            bitmaps.forEach { assertSame(bitmaps.first(),it) }
            for(theme in StageTheme.entries) {
                val varied=settings.copy(theme=theme)
                StageAssets.wheel(context,varied,StageAssets.wheelKey(varied,1200))
            }
            StageAssets.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
            assertTrue(StageAssets.bytes().first<=8*1024*1024)
            assertTrue(StageAssets.bytes().second<=2*1024*1024)
            StageAssets.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
            assertEquals(0 to 0,StageAssets.bytes())
            assertFalse(bitmaps.first().isRecycled)
            assertNotSame(bitmaps.first(),StageAssets.wheel(context,settings,key))
        } finally { pool.shutdownNow() }
    }
    @Test fun photoCacheIsolatedByDirectoryAndRejectsOversizeDecodedAssets() {
        val root=java.io.File(context.cacheDir,"perf-assets-"+java.util.UUID.randomUUID())
        val a=java.io.File(root,"a").apply { mkdirs() }
        val b=java.io.File(root,"b").apply { mkdirs() }
        val id="a".repeat(64)
        val invalid="b".repeat(64)
        fun write(dir: java.io.File,name: String,w: Int,h: Int) {
            val bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888)
            try { java.io.File(dir,name+".png").outputStream().use { assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)) } }
            finally { bitmap.recycle() }
        }
        try {
            write(a,id,32,32)
            write(a,invalid,385,2)
            val assets=ImageAssets(context,a)
            val first=checkNotNull(StageAssets.photo(assets,id))
            assertSame(first,StageAssets.photo(assets,id))
            assertNull(StageAssets.photo(ImageAssets(context,b),id))
            assertNull(StageAssets.photo(assets,invalid))
            StageAssets.clear()
            assertFalse(first.isRecycled)
        } finally { root.deleteRecursively();StageAssets.clear() }
    }
}
