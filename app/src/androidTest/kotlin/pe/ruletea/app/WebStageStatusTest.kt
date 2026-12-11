package pe.ruletea.app

import org.junit.Assert.assertThrows
import org.junit.Test

class WebStageStatusTest {
    @Test fun authenticatedMissingSessionRequiresNewLink() {
        assertThrows(WebSessionExpired::class.java) { checkWebResponseStatus(404,true) }
    }
    @Test fun temporaryFailuresAndBadServiceAddressAreNotTreatedAsExpiration() {
        assertThrows(IllegalStateException::class.java) { checkWebResponseStatus(503,true) }
        val error=assertThrows(IllegalStateException::class.java) { checkWebResponseStatus(404,false) }
        check(error !is WebSessionExpired)
        checkWebResponseStatus(200,true)
        checkWebResponseStatus(201,false)
    }
}
