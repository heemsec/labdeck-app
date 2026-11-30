package dev.heems.labdeck.ui.browser

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.net.tls.TrustEvaluator
import dev.heems.labdeck.security.pin.PinRepository
import java.io.ByteArrayInputStream

@android.annotation.SuppressLint("WebViewClientOnReceivedSslError")
class BrowserClient(
    private val gate: LanGate,
    private val pins: PinRepository,
    private val evaluator: TrustEvaluator,
    private val autoAcceptSameKey: () -> Boolean,
    private val onBlocked: (String, String) -> Unit,
    private val onNavigationBlocked: (String) -> Unit,
    private val onTrust: (TrustDecision) -> Unit,
    private val onRenewed: (TrustDecision.RenewedSameKey) -> Unit,
) : android.webkit.WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url ?: return true
        val scheme = url.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            onNavigationBlocked(url.toString())
            return true
        }
        val host = url.host ?: return true
        val decision = gate.decide(host)
        if (!decision.allowed) {
            onBlocked(decision.host.ifBlank { host }, decision.reason)
            onNavigationBlocked(url.toString())
            return true
        }
        return false
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val host = request.url?.host ?: return blocked()
        val decision = gate.decide(host)
        if (!decision.allowed) {
            onBlocked(decision.host.ifBlank { host }, decision.reason)
            return blocked()
        }
        return null
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
        val key = HostKey.from(error.url)
        val leaf = error.certificate?.x509Certificate
        if (key == null || leaf == null || !gate.decide(key.host).allowed) {
            handler.cancel()
            return
        }
        if (error.primaryError == android.net.http.SslError.SSL_INVALID) {
            handler.cancel()
            return
        }
        val decision = evaluator.evaluate(key, pins.peek(key), listOf(leaf))
        val allow = when (decision) {
            is TrustDecision.Trusted -> true
            is TrustDecision.RenewedSameKey -> if (autoAcceptSameKey()) {
                onRenewed(decision)
                true
            } else {
                onTrust(decision)
                false
            }
            else -> {
                onTrust(decision)
                false
            }
        }
        if (allow) handler.proceed() else handler.cancel()
    }
}

private fun blocked() = WebResourceResponse(
    "text/plain",
    "utf-8",
    403,
    "Blocked by LabDeck",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0)),
)

@SuppressLint("SetJavaScriptEnabled")
fun configureWebView(webView: WebView, serviceId: String, client: BrowserClient) {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        WebViewCompat.setProfile(webView, "svc-$serviceId")
    }
    val cookies = CookieManager.getInstance()
    cookies.setAcceptCookie(true)
    cookies.setAcceptThirdPartyCookies(webView, false)
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        setGeolocationEnabled(false)
        safeBrowsingEnabled = false
    }
    webView.webViewClient = client
}
