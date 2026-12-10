package pe.ruletea.engine
import kotlin.test.*

class AdminToolsTest {
    @Test fun pinValidation() {
        assertTrue(AdminPin.valid("123456"))
        assertFalse(AdminPin.valid("1234"))
        assertFalse(AdminPin.valid("12345a"))
        assertFalse(AdminPin.valid("12345678901"))
    }
    @Test fun saltedPinVerifier() {
        val salt=AdminPin.newSalt()
        val hash=AdminPin.derive("123456",salt)
        assertTrue(AdminPin.matches("123456",salt,hash))
        assertFalse(AdminPin.matches("654321",salt,hash))
        assertFalse(AdminPin.matches("123456",salt,ByteArray(31)))
        assertFalse(AdminPin.matches("123456",ByteArray(16),hash))
    }
    @Test fun csvEscapesAndNeutralizes() {
        assertEquals("\"a,b\"",Csv.field("a,b"))
        assertEquals("\"a\"\"b\"",Csv.field("a\"b"))
        assertEquals("\"'=1+1\"",Csv.field("=1+1"))
        assertEquals("\"'  @SUM(A1)\"",Csv.field("  @SUM(A1)"))
    }
}
