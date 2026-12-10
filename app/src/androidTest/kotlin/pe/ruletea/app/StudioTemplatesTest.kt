package pe.ruletea.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import pe.ruletea.engine.RoundStatus

@RunWith(AndroidJUnit4::class)
class StudioTemplatesTest {
    @Test fun eachTemplateCreatesValidIndependentEvents() {
        assertEquals(6,EventTemplate.entries.size)
        EventTemplate.entries.forEach { template ->
            for(count in listOf(2,template.count,60)) {
                val first=template.create("  Evento QA  ",count,10)
                val second=template.create("Evento QA",count,90)
                assertNotEquals(first.id,second.id)
                assertEquals("Evento QA",first.wheel.title)
                assertEquals(count,first.wheel.segments.size)
                assertEquals(10,first.wheel.durationSeconds)
                assertEquals(90,second.wheel.durationSeconds)
                assertEquals(template.theme,first.theme)
                assertTrue(first.wheel.segments.all { it.imageId==null && it.color in template.theme.colors })
            }
        }
        assertTrue(runCatching { EventTemplate.CUSTOM.create("",12,30) }.isFailure)
        assertTrue(runCatching { EventTemplate.CUSTOM.create("QA",1,30) }.isFailure)
        assertTrue(runCatching { EventTemplate.CUSTOM.create("QA",61,30) }.isFailure)
    }

    @Test fun metricsCountOnlyRetainedRecordsForCurrentEvent() {
        val records=listOf(
            ResultEntry("Event","A",1,"x","r1",RoundStatus.REVEALED),
            ResultEntry("Event","A",2,"x","r2",RoundStatus.REVEALED),
            ResultEntry("Event","B",3,"x","r3",RoundStatus.REVEALED),
            ResultEntry("Event","B",4,"x","r4",RoundStatus.RECOVERED),
            ResultEntry("Event","C",5,"y","r5",RoundStatus.REVEALED),
            ResultEntry("Event","C",6,"x","r6",RoundStatus.PENDING)
        )
        val summary=StudioActivitySummary.from(records,"x")
        assertEquals(3,summary.confirmed)
        assertEquals(1,summary.recovered)
        assertEquals(4,summary.total)
        assertEquals(listOf("A" to 2,"B" to 1),summary.top)
        assertEquals(0,StudioActivitySummary.from(records,"missing").total)
    }

    @Test fun foregroundInkMeetsContrastForSampledOpaqueColors() {
        for(r in 0..255 step 17) for(g in 0..255 step 17) for(b in 0..255 step 17) {
            val color=0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
            assertTrue(StudioContrast.ratio(color,StudioContrast.ink(color))>=4.5)
        }
        assertTrue(StudioContrast.ratio(0xFF1A2230L,0xFFEFF3F8L)>=4.5)
        assertTrue(StudioContrast.ratio(0xFF1A2230L,0xFFABB8C8L)>=4.5)
        assertTrue(StudioContrast.ratio(0xFF342408L,0xFFF0C777L)>=4.5)
    }
}
