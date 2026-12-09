package dev.heems.labdeck.widget

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PauseCallTest {
    @Test
    fun onlyASuccessfulResponseCountsAsPaused() {
        val server = MockWebServer()
        val client = OkHttpClient()
        server.start()
        try {
            listOf(200 to "Paused", 401 to "Check the saved login", 500 to "Couldn't pause the ad blocker").forEach { (code, expected) ->
                server.enqueue(MockResponse().setResponseCode(code))
                val message = postPause(client, server.url("/control/protection").toString(), """{"enabled":false,"duration":600000}""", "lab", "secret-value")
                assertEquals(expected, message)
                assertFalse(message.contains("secret-value"))
                val sent = server.takeRequest()
                assertEquals("POST", sent.method)
                assertFalse(sent.getHeader("Authorization").isNullOrBlank())
            }
        } finally {
            server.shutdown()
        }
    }
}
