package pe.ruletea.engine

import kotlin.test.*

class AssetRulesTest {
    @Test fun identifiersAreNotPaths() {
        assertTrue(AssetRules.validId("a".repeat(64)))
        assertFalse(AssetRules.validId("../photo.png"))
        assertFalse(AssetRules.validId("A".repeat(64)))
        assertFalse(AssetRules.validId("a".repeat(63)))
    }
    @Test fun dimensionsAreBounded() {
        assertTrue(AssetRules.validDimensions(4000,4000))
        assertFalse(AssetRules.validDimensions(100000,100000))
        assertFalse(AssetRules.validDimensions(0,5))
        assertFalse(AssetRules.validDimensions(Int.MAX_VALUE,Int.MAX_VALUE))
        assertEquals(1,AssetRules.sampleSize(384,384))
        assertEquals(8,AssetRules.sampleSize(4000,3000))
        assertFailsWith<IllegalArgumentException> { AssetRules.sampleSize(-1,100) }
    }
}
