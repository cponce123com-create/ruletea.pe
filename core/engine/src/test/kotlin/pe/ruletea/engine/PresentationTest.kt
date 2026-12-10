package pe.ruletea.engine

import kotlin.test.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PresentationTest {
    @Test fun boundariesAreExact() {
        val timeline=PresentationTimeline(ShowTiming.of(45))
        val starts=listOf(0L,15000L,18000L,26000L,36000L,40000L,45000L)
        starts.forEachIndexed { index,t ->
            assertEquals(ShowPhase.entries[index],timeline.frame(t).phase)
            if(index<6) assertEquals(0f,timeline.frame(t).phaseProgress)
        }
        assertEquals(15,timeline.frame(0).introSecondsLeft)
        assertEquals(1,timeline.frame(14999).introSecondsLeft)
        assertEquals(0,timeline.frame(15000).introSecondsLeft)
        assertEquals(ShowPhase.INTRO,timeline.frame(-100).phase)
        assertEquals(ShowPhase.COMPLETE,timeline.frame(999999).phase)
    }
    @Test fun motionAcrossAllDurations() {
        for(seconds in 10..90) {
            val timing=ShowTiming.of(seconds)
            val timeline=PresentationTimeline(timing)
            var prev=0f
            for(i in 0..500) {
                val t=timing.total*i/500
                val v=timeline.wheelFraction(t)
                assertTrue(v>=prev-0.000001f && v in 0f..1f)
                prev=v
            }
            assertEquals(0f,timeline.wheelFraction(timing.intro))
            assertEquals(1f,timeline.wheelFraction(timing.intro+timing.spin))
        }
    }
    @Test fun waveHeadersAndSamples() {
        for(bytes in listOf(PresentationAudio.click(),PresentationAudio.chime())) {
            assertEquals("RIFF",String(bytes,0,4,Charsets.US_ASCII))
            assertEquals("WAVE",String(bytes,8,4,Charsets.US_ASCII))
            assertEquals("data",String(bytes,36,4,Charsets.US_ASCII))
            val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(bytes.size-8,b.getInt(4))
            assertEquals(PresentationAudio.SAMPLE_RATE,b.getInt(24))
            assertEquals(bytes.size-44,b.getInt(40))
            assertEquals(0.toShort(),b.getShort(44))
            assertEquals(0.toShort(),b.getShort(bytes.size-2))
        }
    }
}
