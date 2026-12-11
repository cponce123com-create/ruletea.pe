package pe.ruletea.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.*
import org.junit.Test

class NewDocumentExportTest {
    private val content="Respaldo nuevo verificado".toByteArray()
    @Test fun existingDocumentIsNeverOpenedForWriting() {
        val previous="Respaldo anterior".toByteArray()
        var opened=false
        assertTrue(runCatching {
            publishNewDocument({ByteArrayInputStream(content)},{ByteArrayInputStream(previous)},{opened=true;ByteArrayOutputStream()})
        }.isFailure)
        assertFalse(opened)
    }
    @Test fun validNewDocumentIsReadBackAndPartialWriteIsNotReportedAsSuccess() {
        val output=ByteArrayOutputStream()
        publishNewDocument({ByteArrayInputStream(content)},{ByteArrayInputStream(output.toByteArray())},{output})
        assertArrayEquals(content,output.toByteArray())
        val partial=ByteArrayOutputStream()
        assertTrue(runCatching {
            publishNewDocument({ByteArrayInputStream(content)},{ByteArrayInputStream(partial.toByteArray())},{
                object: OutputStream() {
                    override fun write(b: Int) {
                        if(partial.size()>=4) throw IOException("test")
                        partial.write(b)
                    }
                }
            })
        }.isFailure)
        assertEquals(4,partial.size())
        val lost=ByteArrayOutputStream()
        assertTrue(runCatching {
            publishNewDocument({ByteArrayInputStream(content)},{ByteArrayInputStream(ByteArray(0))},{lost})
        }.isFailure)
    }
    @Test fun sourceFailureAndUnreadableDestinationNeverOpenWriter() {
        var opened=false
        assertTrue(runCatching {
            publishNewDocument({throw IOException("generation failed")},{ByteArrayInputStream(ByteArray(0))},{opened=true;ByteArrayOutputStream()})
        }.isFailure)
        assertFalse(opened)
        assertTrue(runCatching {
            publishNewDocument({ByteArrayInputStream(content)},{throw IOException("cannot verify destination")},{opened=true;ByteArrayOutputStream()})
        }.isFailure)
        assertFalse(opened)
    }
}
