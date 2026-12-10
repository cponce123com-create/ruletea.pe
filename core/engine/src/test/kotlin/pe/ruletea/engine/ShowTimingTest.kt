package pe.ruletea.engine

import kotlin.test.*

class ShowTimingTest {
    @Test fun totalAndPhases() {
        for (seconds in 10..90) {
            val t=ShowTiming.of(seconds)
            assertEquals(seconds*1000L,t.total)
            assertTrue(listOf(t.intro,t.launch,t.cruise,t.brake,t.reveal,t.celebration).all { it>0 })
        }
        assertEquals(21000L,ShowTiming.of(45).spin)
        assertEquals(15000L,ShowTiming.of(45).intro)
    }
    @Test fun motionIsMonotonicAndStopsExactly() {
        for (seconds in 10..90) {
            val t=ShowTiming.of(seconds)
            val a=t.launch.toFloat()/t.spin
            val c=t.cruise.toFloat()/t.spin
            var previous=0f
            for (i in 0..1000) {
                val d=SpinMotion.distance(i/1000f,a,c)
                assertTrue(d>=previous-0.000001f && d in 0f..1f)
                previous=d
            }
            assertEquals(0f,SpinMotion.distance(0f,a,c))
            assertEquals(1f,SpinMotion.distance(1f,a,c))
        }
    }
}
