package pe.ruletea.engine

import kotlin.test.*

class PickerReturnGateTest {
    @Test fun matchingResultIsOneShotAndOnlyWithinShortWindow() {
        val gate=PickerReturnGate()
        assertFalse(gate.begin("photo",0,false))
        assertFalse(gate.complete("photo",0,true,true))
        assertTrue(gate.begin("photo",100,true))
        assertFalse(gate.begin("backup",101,true))
        assertTrue(gate.complete("photo",30_100,true,true))
        assertFalse(gate.complete("photo",30_100,true,true))
        assertTrue(gate.begin("photo",100,true))
        assertFalse(gate.complete("photo",30_101,true,true))
    }
    @Test fun unrelatedReturnLockOrExpiredForegroundNeverUnlocks() {
        val gate=PickerReturnGate()
        for(reason in 0..4) {
            assertTrue(gate.begin("file",100,true))
            when(reason) {
                0 -> assertFalse(gate.complete("other",101,true,true))
                1 -> assertFalse(gate.complete("file",101,false,true))
                2 -> assertFalse(gate.complete("file",101,true,false))
                3 -> assertFalse(gate.complete("file",99,true,true))
                else -> { gate.cancel();assertFalse(gate.complete("file",101,true,true)) }
            }
            assertFalse(gate.complete("file",101,true,true))
        }
        assertFailsWith<IllegalArgumentException> { PickerReturnGate(30_001) }
        assertFailsWith<IllegalArgumentException> { gate.begin("",0,true) }
    }
}
