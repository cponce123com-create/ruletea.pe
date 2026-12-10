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
}
