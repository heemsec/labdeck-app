package dev.heems.labdeck.integrations

import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.readCapped
import dev.heems.labdeck.net.tls.PinException
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.widget.CleartextLogin
import dev.heems.labdeck.widget.cleartextLogin
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

const val INTEGRATION_BODY_CAP = 1_048_576

sealed class CallResult<out T> {
    data class Ok<T>(val value: T) : CallResult<T>()
    data class Failed(val failure: CallFailure) : CallResult<Nothing>()
}

enum class CallFailure {
    BLOCKED,
    DNS,
    CLEARTEXT,
    UNAUTHORIZED,
    TIMEOUT,
    MALFORMED,
    HTTP,
    TLS,
    NO_PIN,
    CERT_CHANGED,
    REFUSED,
    RATE_LIMITED,
    REDIRECT,
    SERVER,
    OVERSIZE,
    NEEDS_CONFIRM,
    NEEDS_POWER_TOKEN,
    TWO_FACTOR,
}

fun failureText(failure: CallFailure): String = when (failure) {
    CallFailure.BLOCKED -> "That address is not on the LAN."
    CallFailure.DNS -> "The host name could not be found."
    CallFailure.CLEARTEXT -> "Turn on Allow plain HTTP for this origin."
    CallFailure.UNAUTHORIZED -> "Check the saved login."
    CallFailure.TIMEOUT -> "The service did not answer in time."
    CallFailure.MALFORMED -> "The service sent a response this app could not read."
    CallFailure.TLS -> "The connection could not be verified."
    CallFailure.NO_PIN -> "No saved certificate yet. Review it, then try again."
    CallFailure.CERT_CHANGED -> "The certificate changed. Review it before trusting the new one."
    CallFailure.REFUSED -> "The service refused the connection."
    CallFailure.RATE_LIMITED -> "The service asked us to wait."
    CallFailure.REDIRECT -> "The service tried to redirect. That was not followed."
    CallFailure.SERVER -> "The service reported an error."
    CallFailure.OVERSIZE -> "The response was too large."
    CallFailure.NEEDS_CONFIRM -> "Confirm this power action."
    CallFailure.NEEDS_POWER_TOKEN -> "Save a power token and turn power actions on."
    CallFailure.HTTP -> "The request did not succeed."
    CallFailure.TWO_FACTOR -> "This login needs a second factor. Enter it in Nginx Proxy Manager, then try again."
}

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
    private val callTimeoutMs: Long = 20_000,
    private val bodyCap: Int = INTEGRATION_BODY_CAP,
) : Wire {
    override fun exchange(request: WireRequest): CallResult<WireReply> {
        val decision = gate.decide(request.url, asUrl = true)
        if (!decision.allowed) return CallResult.Failed(CallFailure.BLOCKED)
        if (cleartextLogin(request.url, cleartextAllowlist, lanAllowed = true) is CleartextLogin.Refuse) {
            return CallResult.Failed(CallFailure.CLEARTEXT)
        }
        if (request.headers.values.any { value -> value.any { it.isISOControl() } }) {
            return CallResult.Failed(CallFailure.MALFORMED)
        }
        return try {
            val call = Request.Builder().url(request.url)
            request.headers.forEach { (name, value) -> call.header(name, value) }
            when (request.method) {
                "GET" -> call.get()
                else -> call.method(request.method, (request.body ?: "").toRequestBody(request.contentType.toMediaType()))
            }
            val client = clientFor(request.url).newBuilder().callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS).build()
            client.newCall(call.build()).execute().use { response ->
                val length = response.body.contentLength()
                val bytes = readCapped(length, response.body.byteStream(), bodyCap)
                    ?: return CallResult.Failed(CallFailure.OVERSIZE)
                CallResult.Ok(WireReply(response.code, bytes.toString(Charsets.UTF_8)))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            CallResult.Failed(failureFor(error))
        }
    }
}

internal fun failureFor(error: Throwable): CallFailure {
    val pin = generateSequence(error) { it.cause }.filterIsInstance<PinException>().firstOrNull()
    if (pin != null) {
        return when (pin.decision) {
            is TrustDecision.Mismatch, is TrustDecision.RenewedSameKey -> CallFailure.CERT_CHANGED
            is TrustDecision.NeedsApproval -> CallFailure.NO_PIN
            is TrustDecision.Trusted -> CallFailure.TLS
        }
    }
    if (error is SocketTimeoutException) return CallFailure.TIMEOUT
    if (error is ConnectException) return CallFailure.REFUSED
    if (error is UnknownHostException) {
        return if (error.message?.startsWith("Blocked") == true) CallFailure.BLOCKED else CallFailure.DNS
    }
    if (error is SSLException) return CallFailure.TLS
    if (error is IllegalArgumentException) return CallFailure.MALFORMED
    if (error is IOException && error.message?.contains("timeout", ignoreCase = true) == true) return CallFailure.TIMEOUT
    return CallFailure.HTTP
}

fun replyFailure(code: Int): CallFailure? = when (code) {
    in 200..299 -> null
    401, 403 -> CallFailure.UNAUTHORIZED
    429 -> CallFailure.RATE_LIMITED
    in 300..399 -> CallFailure.REDIRECT
    in 500..599 -> CallFailure.SERVER
    else -> CallFailure.HTTP
}

internal fun joinUrl(base: String, path: String): String =
    base.trim().trimEnd('/') + "/" + path.trimStart('/')

internal fun encodePath(segment: String): String =
    java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

internal fun jsonString(value: String): String = JsonPrimitive(value).toString()
