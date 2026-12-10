package pe.ruletea.engine
import kotlin.test.*
class WheelTest {
    @Test fun allSegmentsAlign() {
        for (n in 2..60) for (i in 0 until n) for (start in listOf(0f, 45f, 359f, -40f, 7000f)) {
            val target = WheelEngine.targetAngle(start,n,i)
            assertEquals(i, WheelEngine.indexAtPointer(target,n))
            assertTrue(target > start)
        }
    }
    @Test fun invalidConfigRejected() {
        assertFailsWith<IllegalArgumentException> { WheelConfig("Test", emptyList(), 45) }
    }
    @Test fun selectionInBounds() {
        val config = WheelConfig("Demo", listOf(Segment("A",0xFF112233),Segment("B",0xFF445566)),45)
        val engine = WheelEngine()
        repeat(1000) { assertTrue(engine.select(config) in config.segments.indices) }
    }
}
