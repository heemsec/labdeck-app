package dev.heems.labdeck.integrations

import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.widget.cleartextLogin
import dev.heems.labdeck.widget.CleartextLogin
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

sealed class CallResult<out T> {
    data class Ok<T>(val value: T) : CallResult<T>()
    data class Failed(val failure: CallFailure) : CallResult<Nothing>()
}

enum class CallFailure { BLOCKED, CLEARTEXT, UNAUTHORIZED, TIMEOUT, MALFORMED, HTTP }

data class WireRequest(
    val url: String,
    val method: String,
    val body: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val contentType: String = "application/json",
)

data class WireReply(val code: Int, val body: String)

fun interface Wire {
    fun exchange(request: WireRequest): CallResult<WireReply>
}

class GatedWire(
    private val gate: LanGate,
    private val clientFor: (String) -> OkHttpClient,
    private val cleartextAllowlist: Set<String>,
) : Wire {
    override fun exchange(request: WireRequest): CallResult<WireReply> {
        val decision = gate.decide(request.url, asUrl = true)
        if (!decision.allowed) return CallResult.Failed(CallFailure.BLOCKED)
        if (cleartextLogin(request.url, cleartextAllowlist, lanAllowed = true) is CleartextLogin.Refuse) {
            return CallResult.Failed(CallFailure.CLEARTEXT)
        }
        return try {
            val call = Request.Builder().url(request.url)
            request.headers.forEach { (name, value) -> call.header(name, value) }
            when (request.method) {
                "GET" -> call.get()
                else -> call.method(request.method, (request.body ?: "").toRequestBody(request.contentType.toMediaType()))
            }
            clientFor(request.url).newCall(call.build()).execute().use { response ->
                CallResult.Ok(WireReply(response.code, response.body?.string().orEmpty()))
            }
        } catch (_: SocketTimeoutException) {
            CallResult.Failed(CallFailure.TIMEOUT)
        } catch (error: IOException) {
            if (error.message?.contains("timeout", ignoreCase = true) == true) {
                CallResult.Failed(CallFailure.TIMEOUT)
            } else {
                CallResult.Failed(CallFailure.HTTP)
            }
        }
    }
}

fun OkHttpClient.withCallTimeout(seconds: Long): OkHttpClient =
    newBuilder().callTimeout(seconds, TimeUnit.SECONDS).build()

fun replyFailure(code: Int): CallFailure? = when (code) {
    in 200..299 -> null
    401, 403 -> CallFailure.UNAUTHORIZED
    else -> CallFailure.HTTP
}

internal fun joinUrl(base: String, path: String): String =
    base.trim().trimEnd('/') + "/" + path.trimStart('/')

internal fun jsonString(value: String): String = buildString {
    append('"')
    value.forEach { char ->
        when (char) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            else -> append(char)
        }
    }
    append('"')
}
