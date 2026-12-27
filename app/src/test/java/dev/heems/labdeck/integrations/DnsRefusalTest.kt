package dev.heems.labdeck.integrations

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.UnknownHostException

class DnsRefusalTest {
    @Test
    fun aGateRefusalIsNotReportedAsAMissingHost() {
        assertEquals(CallFailure.BLOCKED, failureFor(UnknownHostException("Blocked nas.lab: BLOCKED_RESOLVED_NOT_PRIVATE")))
        assertEquals(CallFailure.DNS, failureFor(UnknownHostException("nas.lab")))
        assertEquals("The host name could not be found.", failureText(CallFailure.DNS))
    }
}
