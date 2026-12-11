package pe.ruletea.engine

import kotlin.test.*
import kotlin.math.abs

class CinematicMotionTest {
    @Test fun easedDistanceIsBoundedMonotonicAndEndsExactly() {
        for(seconds in 10..90) {
            val timing=ShowTiming.of(seconds)
            val launch=timing.launch.toFloat()/timing.spin
            val cruise=timing.cruise.toFloat()/timing.spin
            var previous=0f
            for(i in 0..1000) {
                val x=CinematicMotion.distance(i/1000f,launch,cruise)
                assertTrue(x.isFinite() && x in 0f..1f)
                assertTrue(x>=previous-0.000001f)
                previous=x
            }
            assertEquals(0f,CinematicMotion.distance(0f,launch,cruise))
            assertEquals(1f,CinematicMotion.distance(1f,launch,cruise))
        }
    }

    @Test fun cuesAreContinuousAndAccessibilityDisablesAnimation() {
        for(phase in ShowPhase.entries) {
            for(i in 0..100) {
                val p=i/100f
                val cue=CinematicMotion.cue(phase,p,true,false,true)
                assertTrue(cue.zoom in 1f..1.081f && cue.light in 0f..1f)
                assertTrue(cue.sweep in 0f..1f && cue.reveal in 0f..1f)
                assertEquals(CinematicCue(),CinematicMotion.cue(phase,p,true,true,true))
                assertEquals(CinematicCue(),CinematicMotion.cue(phase,p,false,false,true))
                assertEquals(1f,CinematicMotion.cue(phase,p,true,false,false).zoom)
                assertTrue(CinematicMotion.tickPitch(phase,p) in .79f..1.11f)
                if(phase==ShowPhase.CELEBRATION) assertEquals(p,cue.celebration)
                else assertEquals(-1f,cue.celebration)
            }
        }
        ShowPhase.entries.zipWithNext().forEach { (before,after) ->
            val a=CinematicMotion.cue(before,1f,true,false,true)
            val b=CinematicMotion.cue(after,0f,true,false,true)
            assertTrue(abs(a.zoom-b.zoom)<.0001f)
            assertTrue(abs(a.light-b.light)<.0001f)
        }
        assertTrue(CinematicMotion.musicGain(ShowPhase.REVEAL)<CinematicMotion.musicGain(ShowPhase.CRUISE))
        assertEquals(0f,CinematicMotion.musicGain(ShowPhase.COMPLETE))
    }
}
