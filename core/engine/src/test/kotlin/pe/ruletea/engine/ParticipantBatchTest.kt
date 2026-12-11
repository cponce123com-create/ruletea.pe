package pe.ruletea.engine

import kotlin.test.*

class ParticipantBatchTest {
    @Test fun reviewWarnsWithoutRemovingNamesAndPreservesOrder() {
        val old=listOf(FreeParticipant("old","Ana María",true))
        val preview=ParticipantBatch.preview("  Ana María  \n\nLuis\r\nLUIS\nMaría",old)
        assertEquals(listOf("Ana María","Luis","LUIS","María"),preview.rows.map { it.alias })
        assertEquals(listOf(1,3,4,5),preview.rows.map { it.line })
        assertEquals(2,preview.duplicates)
        assertFalse(preview.canRegister(false))
        assertTrue(preview.canRegister(true))
        val event=EventOperations("event",participants=old)
        val batch=preview.rows.mapIndexed { index,row -> FreeParticipant("p"+index,row.alias) }
        val saved=assertIs<OperationResult.Saved>(event.apply(EventCommand.RegisterBatch(batch))).value
        assertEquals(old+batch,saved.participants)
        assertEquals(listOf(2,3,4,5),saved.eligibleParticipants().map { it.index+1 })
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),saved.apply(EventCommand.RegisterBatch(batch)))
        assertEquals(OperationResult.Rejected(OperationError.DUPLICATE),event.apply(EventCommand.RegisterBatch(listOf(batch[0],batch[0]))))
        assertEquals(OperationResult.Rejected(OperationError.INVALID),event.apply(EventCommand.RegisterBatch(emptyList())))
        assertEquals(OperationResult.Rejected(OperationError.INVALID),event.apply(EventCommand.RegisterBatch(listOf(FreeParticipant("x","Otro",true)))))
        assertEquals(OperationResult.Rejected(OperationError.CLOSED),event.copy(closedAt=1).apply(EventCommand.RegisterBatch(batch)))
    }
    @Test fun capacityInvalidInputAndEmptyPreviewAreAtomic() {
        val roster=List(499) { FreeParticipant("p"+it,"Persona "+it) }
        val event=EventOperations("e",participants=roster)
        val two=listOf(FreeParticipant("x","X"),FreeParticipant("y","Y"))
        assertEquals(OperationResult.Rejected(OperationError.LIMIT),event.apply(EventCommand.RegisterBatch(two)))
        assertEquals(roster,event.participants)
        assertFalse(ParticipantBatch.preview("X\nY",roster).canRegister(true))
        assertFalse(ParticipantBatch.preview("   \n ",roster).canRegister(true))
        assertEquals(2,ParticipantBatch.preview("A".repeat(61)+"\nB\u0001C",emptyList()).invalid)
        assertFalse(ParticipantBatch.preview("A".repeat(61),emptyList()).canRegister(true))
        assertTrue(ParticipantBatch.preview("a".repeat(ParticipantBatch.MAX_TEXT+1),emptyList()).tooLarge)
        assertTrue(ParticipantBatch.preview(List(501) { "a" }.joinToString("\n"),emptyList()).tooLarge)
        assertEquals(500,assertIs<OperationResult.Saved>(event.apply(EventCommand.RegisterBatch(two.take(1)))).value.participants.size)
    }
}
