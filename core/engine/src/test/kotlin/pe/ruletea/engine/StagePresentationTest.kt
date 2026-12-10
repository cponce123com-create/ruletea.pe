package pe.ruletea.engine

import kotlin.test.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class StagePresentationTest {
    @Test fun layoutFitsLandscapePortraitAndWideDisplays() {
        for((w,h) in listOf(1920f to 1080f,1280f to 720f,800f to 360f,360f to 800f,1024f to 768f,720f to 720f)) {
            val layout=StageLayout.of(w,h)
            val r=layout.diameter/2
            assertTrue(layout.centerX-r>=0 && layout.centerX+r<=w)
            assertTrue(layout.centerY-r>=0 && layout.centerY+r<=h)
            assertTrue(layout.panelX-layout.panelWidth/2>=0 && layout.panelX+layout.panelWidth/2<=w)
            assertTrue(layout.panelY-layout.panelHeight/2>=0 && layout.panelY+layout.panelHeight/2<=h)
            if(layout.wide) assertTrue(layout.centerX+r<layout.panelX-layout.panelWidth/2)
            else assertTrue(layout.centerY+r<layout.panelY-layout.panelHeight/2)
        }
        assertFailsWith<IllegalArgumentException>{StageLayout.of(0f,100f)}
        assertFailsWith<IllegalArgumentException>{StageLayout.of(100f,Float.NaN)}
    }
    @Test fun ambientWaveIsOriginalBoundedPcmWithQuietEndpoints() {
        val bytes=PresentationAudio.ambient()
        val pcm=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF",String(bytes.copyOfRange(0,4),Charsets.US_ASCII))
        assertEquals("WAVE",String(bytes.copyOfRange(8,12),Charsets.US_ASCII))
        assertEquals(PresentationAudio.SAMPLE_RATE,pcm.getInt(24))
        assertEquals(4*PresentationAudio.SAMPLE_RATE*2,pcm.getInt(40))
        assertEquals(44+4*PresentationAudio.SAMPLE_RATE*2,bytes.size)
        assertEquals(0,pcm.getShort(44).toInt())
        assertEquals(0,pcm.getShort(bytes.size-2).toInt())
        assertTrue((44 until bytes.size step 2).any { pcm.getShort(it).toInt()!=0 })
        assertTrue(bytes.contentEquals(PresentationAudio.ambient()))
    }
}
