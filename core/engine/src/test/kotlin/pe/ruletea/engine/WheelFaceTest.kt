package pe.ruletea.engine

import kotlin.test.*
import kotlin.math.abs

class WheelFaceTest {
    private fun segments(count: Int,label: (Int)->String)=List(count) { i -> Segment(label(i),0xFF234567) }

    @Test fun denseCodesPreserveUniqueOriginalNumbersAndPublicPrefixes() {
        for(count in listOf(2,26,36,40,50,60)) {
            val numbers=segments(count) { (it*2+7).toString().padStart(2,'0') }
            val face=WheelFace(numbers)
            assertEquals(if(count<=36) WheelLabelMode.FULL else WheelLabelMode.ORIGINAL_NUMBERS,face.mode)
            assertEquals(numbers.map { it.label },numbers.indices.map { face.code(it) })
            assertFalse(face.needsLegend)
            val names=segments(count) { (it*2+7).toString().padStart(2,'0')+" · Persona "+it }
            val named=WheelFace(names)
            assertEquals(if(count<=36) WheelLabelMode.FULL else WheelLabelMode.ORIGINAL_PREFIXES,named.mode)
            assertEquals(count>36,named.needsLegend)
            if(count>36) assertEquals("07",named.code(0))
            assertTrue(named.legend(count-1).endsWith(names.last().label))
            assertTrue(named.description.contains(count.toString()))
        }
    }

    @Test fun repeatedOrLongLabelsHaveExplicitSlotReferencesWithoutChangingSelection() {
        for(count in 2..60) {
            val original=segments(count) { if(it%2==0) "Premio repetido" else "Obsequio con etiqueta extensa" }
            val face=WheelFace(original)
            assertEquals(count>36,face.compact)
            assertEquals(count>36,face.needsLegend)
            for(index in original.indices) {
                val angle=WheelEngine.targetAngle(0f,count,index)
                assertEquals(index,WheelEngine.indexAtPointer(angle,count))
                if(count>36) {
                    assertEquals((index+1).toString().padStart(2,'0'),face.code(index))
                    assertEquals("Casilla "+face.code(index),face.reference(index))
                } else {
                    assertNull(face.reference(index))
                    assertEquals(original[index].label,face.code(index))
                }
                assertTrue(face.legend(index).endsWith(original[index].label))
            }
            assertEquals(original,face.segments)
        }
        assertEquals(WheelLabelMode.SLOT_REFERENCES,WheelFace(segments(60) { "01" }).mode)
        assertEquals(WheelLabelMode.SLOT_REFERENCES,WheelFace(segments(60) { "01 · Homónimo" }).mode)
        assertFailsWith<IllegalArgumentException> { WheelFace(segments(1) { "uno" }) }
    }

    @Test fun centeredFitKeepsPointerAndDepthInsideViewportWithCinematicZoom() {
        for((w,h) in listOf(320f to 180f,360f to 540f,240f to 320f,800f to 360f,1920f to 1080f))
            for(tilt in listOf(0f,18f,28f,30f)) for(zoom in listOf(1f,1.08f)) {
                val radius=WheelViewport.radius(w,h,tilt,zoom)
                val camera=WheelProjection(tilt)
                assertTrue(radius>0)
                fun inside(p: ProjectedPoint) {
                    assertTrue(abs(p.x)*radius*zoom < w/2)
                    assertTrue(abs(p.y)*radius*zoom < h/2)
                }
                for(i in 0..359) for(z in listOf(0f,-.2f)) inside(camera.rim(i.toFloat(),z=z))
                for(x in listOf(-.16f,.16f)) for(y in listOf(-1.19f,-.75f)) inside(camera.project(x,y))
                inside(ProjectedPoint(1.16f,1.25f))
                for(count in 2..60) {
                    val step=360f/count
                    assertEquals(0f,WheelViewport.pointerFlex(12f,count,false,false))
                    assertEquals(0f,WheelViewport.pointerFlex(12f,count,true,true))
                    assertTrue(WheelViewport.pointerFlex(step/2,count,true,false)<=minOf(10f,step*.35f)+.0001f)
                    assertTrue(WheelViewport.pointerFlex(-step/2,count,true,false)>=0)
                }
            }
        assertFailsWith<IllegalArgumentException> { WheelViewport.radius(0f,50f,0f,1f) }
        assertFailsWith<IllegalArgumentException> { WheelViewport.radius(50f,50f,0f,1.5f) }
    }

    @Test fun stageLayoutReservesReadablePanelSpaceAtLargeFonts() {
        assertFalse(StageViewport.wide(320f,800f,1f))
        assertTrue(StageViewport.wide(720f,360f,1f))
        assertFalse(StageViewport.wide(520f,320f,2f))
        assertTrue(StageViewport.wide(720f,360f,2f))
        assertTrue(StageViewport.panelFraction(800f,2f)>StageViewport.panelFraction(800f,1f))
        assertTrue(StageViewport.panelFraction(300f,1f)>StageViewport.panelFraction(800f,1f))
        assertFailsWith<IllegalArgumentException> { StageViewport.wide(Float.NaN,300f,1f) }
    }
}
