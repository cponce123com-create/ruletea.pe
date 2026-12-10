package pe.ruletea.engine

import kotlin.test.*
import kotlin.math.abs

class WheelProjectionTest {
    @Test fun frontalFaceKeepsCoordinates() {
        val camera=WheelProjection(0f)
        assertEquals(ProjectedPoint(0.7f,-0.8f),camera.project(0.7f,-0.8f))
        assertFalse(camera.sideVisible(90f))
    }
    @Test fun perspectiveHasVisibleDepth() {
        val camera=WheelProjection(28f)
        assertTrue(camera.sideVisible(90f))
        assertFalse(camera.sideVisible(-90f))
        val near=camera.project(0.7f,0.7f)
        val far=camera.project(0.7f,-0.7f)
        assertTrue(near.x>far.x)
        assertTrue(camera.rim(90f,z=-0.20f).y>camera.rim(90f).y)
    }
    @Test fun projectionPreservesPointerAlignment() {
        for(tilt in listOf(0f,18f,28f)) {
            val camera=WheelProjection(tilt)
            for(count in 2..60) for(index in 0 until count) {
                val angle=WheelEngine.targetAngle(0f,count,index)%360f
                val mid=-90f+(index+0.5f)*360f/count+angle
                val p=camera.rim(mid)
                val top=camera.rim(-90f)
                assertTrue(abs(p.x-top.x)<0.00002f && abs(p.y-top.y)<0.00002f)
            }
        }
    }
    @Test fun modelRejectsInvalidCamera() {
        assertFailsWith<IllegalArgumentException> { WheelProjection(70f) }
        assertFailsWith<IllegalArgumentException> { WheelProjection(18f,0.1f) }
        assertFailsWith<IllegalArgumentException> { WheelProjection(Float.NaN) }
    }
}
