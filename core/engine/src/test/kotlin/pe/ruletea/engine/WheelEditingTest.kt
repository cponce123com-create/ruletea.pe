package pe.ruletea.engine

import kotlin.test.*

class WheelEditingTest {
    @Test fun movePreservesEveryEntryAtBounds() {
        for(count in 2..60) {
            val items=(0 until count).toList()
            assertEquals(items.drop(1)+0,WheelEditing.move(items,0,count-1))
            assertEquals(listOf(count-1)+items.dropLast(1),WheelEditing.move(items,count-1,0))
            assertEquals(items,WheelEditing.move(items,0,0))
            assertFailsWith<IllegalArgumentException> { WheelEditing.move(items,0,count) }
        }
        assertFailsWith<IllegalArgumentException> { WheelEditing.move(listOf(1),0,0) }
    }
    @Test fun distributionKeepsLabelsColorsAndImagesAndIsDeterministic() {
        val original=List(60) { i -> Segment(listOf("A","B","C")[i/20],0xFF000000L+i,"a".repeat(64)) }
        val distributed=WheelEditing.spread(original) { it.label }
        assertEquals(original.toSet(),distributed.toSet())
        assertEquals(original.size,distributed.size)
        assertTrue(distributed.zipWithNext().all { it.first.label!=it.second.label })
        assertEquals(distributed,WheelEditing.spread(original) { it.label })
        val dominated=listOf("A","A","A","B")
        assertEquals(dominated.sorted(),WheelEditing.spread(dominated){it}.sorted())
        assertEquals(listOf("A","A"),WheelEditing.spread(listOf("A","A")){it})
    }
    @Test fun rgbRequiresSixHexDigitsAndRoundTrips() {
        for(color in listOf(0xFF000000L,0xFFFFFFFFL,0xFF123ABC,0xFF00FF00)) {
            assertEquals(color,WheelEditing.parseRgb(WheelEditing.rgbHex(color)))
        }
        assertEquals(0xFFABCDEF,WheelEditing.parseRgb("abcdef"))
        for(value in listOf("","#","#123","#AA123456","FF00GG","-12345","1234567")) assertNull(WheelEditing.parseRgb(value))
        assertFailsWith<IllegalArgumentException> { WheelEditing.rgbHex(0x00FFFFFF) }
    }
    @Test fun batchPatchPreservesFieldsNotExplicitlyChanged() {
        val original=Segment("Original",0xFF123456,"b".repeat(64))
        assertEquals(original,SegmentEdit().apply(original))
        assertEquals(original.copy(label="Nuevo"),SegmentEdit(label="Nuevo").apply(original))
        assertEquals(original.copy(color=0xFF654321,imageId=null),SegmentEdit(color=0xFF654321,clearImage=true).apply(original))
        assertFailsWith<IllegalArgumentException> { SegmentEdit(label=" ") }
        assertFailsWith<IllegalArgumentException> { SegmentEdit(color=0x123456) }
    }
}
