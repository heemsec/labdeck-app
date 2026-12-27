package dev.heems.labdeck.integrations.npm

import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NpmLoginTest {
    @Test
    fun aBadLoginAndAnExpiredTokenAreUnauthorized() {
        assertEquals(CallFailure.UNAUTHORIZED, failure(400, """{"error":{"code":400,"message":"Invalid email or password"}}"""))
        assertEquals(CallFailure.UNAUTHORIZED, failure(400, """{"error":{"code":400,"message":"Token has expired"}}"""))
        val summary = NginxProxyManager(body(400, """{"error":{"code":400,"message":"Token has expired"}}"""))
            .summary("https://npm.example.lab", "jwt")
        assertEquals(CallFailure.UNAUTHORIZED, (summary as CallResult.Failed).failure)
    }

    @Test
    fun aValidationErrorStaysABadRequest() {
        assertEquals(
            CallFailure.HTTP,
            failure(400, """{"error":{"code":400,"message":"data must have required property 'secret'"}}"""),
        )
    }

    @Test
    fun twoFactorIsReadFromTheJson() {
        assertEquals(CallFailure.TWO_FACTOR, failure(200, """{"requires_2fa":true,"challenge_token":"abc"}"""))
        assertEquals(CallFailure.TWO_FACTOR, failure(200, """{"requires2fa":true,"challengeToken":"abc"}"""))
        assertEquals(CallFailure.MALFORMED, failure(200, """{"token":null,"expires":"2026-12-10T09:34:00.000Z"}"""))
        assertEquals(CallFailure.MALFORMED, failure(200, """{"error":"no token"}"""))
        val ok = NginxProxyManager(body(200, """{"token":"jwt","expires":"2026-12-10T09:34:00.000Z"}"""))
            .login("https://npm.example.lab", "lab@example.lab", "secret")
        assertTrue(ok is CallResult.Ok)
    }

    private fun failure(code: Int, payload: String): CallFailure {
        val result = NginxProxyManager(body(code, payload)).login("https://npm.example.lab", "lab@example.lab", "secret")
        return (result as CallResult.Failed).failure
    }

    private fun body(code: Int, payload: String): Wire = Wire { CallResult.Ok(WireReply(code, payload)) }
}
