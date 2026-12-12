package dev.heems.labdeck.ui.browser

import android.annotation.SuppressLint
import androidx.annotation.RequiresFeature
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.heems.labdeck.net.EvalMode
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.MismatchReason
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.net.tls.TrustEvaluator
import dev.heems.labdeck.net.tls.digestsEqual
import dev.heems.labdeck.net.tls.sha256Hex
import dev.heems.labdeck.net.tls.toObserved
import dev.heems.labdeck.security.pin.PinRepository
import java.io.ByteArrayInputStream

fun interface BlockedRecorder {
    fun record(host: String, port: Int, reasonCode: String, source: String)
}

@android.annotation.SuppressLint("WebViewClientOnReceivedSslError")
class BrowserClient(
    private val gate: LanGate,
    private val pins: PinRepository,
    private val evaluator: TrustEvaluator,
    private val onBlocked: BlockedRecorder,
    private val hooks: () -> BrowserSessions.Hooks,
) : android.webkit.WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url ?: return true
        val scheme = url.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            hooks().onNavigationBlocked(url.toString(), "BLOCKED_SCHEME")
            return true
        }
        val syntax = gate.checkSyntax(url.toString(), asUrl = true)
        if (!syntax.allowed) {
            logWeb(url, syntax.reason)
            hooks().onNavigationBlocked(url.toString(), syntax.reason)
            return true
        }
        return false
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val url = request.url ?: return blocked()
        val decision = gate.decide(url.host ?: "", EvalMode.WEBVIEW_PREFLIGHT)
        if (!decision.allowed) {
            logWeb(url, decision.reason)
            return blocked()
        }
        return null
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true

    override fun onPageCommitVisible(view: WebView, url: String) {
        val key = HostKey.from(url) ?: return
        if (key != hooks().mainFrame()) return
        val pin = pins.peek(key) ?: return
        if (pin.mode != PinMode.LEAF.name) return
        val leaf = view.certificate?.x509Certificate ?: return
        val cert = sha256Hex(leaf.encoded)
        val spki = sha256Hex(leaf.publicKey.encoded)
        if (!digestsEqual(cert, pin.certSha256) && !digestsEqual(spki, pin.spkiSha256)) {
            view.stopLoading()
            hooks().onTrust(key, TrustDecision.Mismatch(pin, leaf.toObserved(), false, MismatchReason.DIFFERENT_CERT), true)
        }
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
        val key = HostKey.from(error.url)
        val leaf = error.certificate?.x509Certificate
        if (key == null || leaf == null || !gate.checkSyntax(key.host).allowed) {
            handler.cancel()
            return
        }
        if (error.primaryError == android.net.http.SslError.SSL_INVALID) {
            handler.cancel()
            return
        }
        val decision = evaluator.evaluate(key, pins.peek(key), listOf(leaf))
        val current = hooks()
        val main = key == current.mainFrame()
        val allow = when (decision) {
            is TrustDecision.Trusted -> true
            is TrustDecision.RenewedSameKey -> if (current.autoAcceptSameKey()) {
                current.onRenewed(decision)
                true
            } else {
                current.onTrust(key, decision, main)
                false
            }
            else -> {
                current.onTrust(key, decision, main)
                false
            }
        }
        if (allow) handler.proceed() else handler.cancel()
    }

    private fun logWeb(url: Uri, reason: String) {
        val key = HostKey.from(url.toString())
        val port = key?.port ?: url.port.takeIf { it > 0 } ?: if (url.scheme == "http") 80 else 443
        onBlocked.record(key?.host ?: url.host.orEmpty(), port, reason, "webview")
    }
}

fun interceptAllows(gate: LanGate, host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    return gate.decide(host, EvalMode.WEBVIEW_PREFLIGHT).allowed
}

private fun blocked() = WebResourceResponse(
    "text/plain",
    "utf-8",
    403,
    "Blocked by HomeLab Deck",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0)),
)

private class ProfileWorker(
    private val gate: LanGate,
    private val log: BlockedRecorder,
) : android.webkit.ServiceWorkerClient() {
    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? =
        gateWorker(gate, log, request)
}

private class LanGateServiceWorkerClient(
    private val gate: LanGate,
    private val log: BlockedRecorder,
) : ServiceWorkerClientCompat() {
    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? =
        gateWorker(gate, log, request)
}

private fun gateWorker(gate: LanGate, log: BlockedRecorder, request: WebResourceRequest): WebResourceResponse? {
    val host = request.url?.host
    val decision = gate.decide(host ?: "", dev.heems.labdeck.net.EvalMode.WEBVIEW_PREFLIGHT)
    if (!decision.allowed) {
        val key = request.url?.let { HostKey.from(it.toString()) }
        val port = key?.port ?: request.url?.port?.takeIf { it > 0 } ?: if (request.url?.scheme == "http") 80 else 443
        log.record(key?.host ?: host.orEmpty(), port, decision.reason, "webview")
        return blocked()
    }
    return null
}

@SuppressLint("SetJavaScriptEnabled")
fun configureWebView(
    webView: WebView,
    serviceId: String,
    serviceUrl: String,
    client: BrowserClient,
    gate: LanGate,
    log: BlockedRecorder,
) {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        applyServiceProfile(webView, serviceId)
    }
    val cookies = if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        serviceProfile(webView).cookieManager
    } else {
        android.webkit.CookieManager.getInstance()
    }
    cookies.setAcceptCookie(true)
    cookies.setAcceptThirdPartyCookies(webView, false)
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        setGeolocationEnabled(false)
        safeBrowsingEnabled = false
    }
    dev.heems.labdeck.ui.certs.WebViewSsl.track(webView)
    webView.webViewClient = client
    webView.webChromeClient = object : android.webkit.WebChromeClient() {
        override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
            request.deny()
        }

        override fun onReceivedIcon(view: WebView, icon: android.graphics.Bitmap) {
            val page = view.url
            val appContext = view.context.applicationContext
            val copy = icon.copy(icon.config ?: android.graphics.Bitmap.Config.ARGB_8888, false)
            dev.heems.labdeck.ui.icons.IconCaptureQueue.submit {
                if (!dev.heems.labdeck.ui.icons.iconCaptureAllowed(page, serviceUrl, gate)) return@submit
                val host = page?.let { dev.heems.labdeck.net.tls.HostKey.from(it)?.host } ?: return@submit
                if (dev.heems.labdeck.ui.icons.FaviconStore.saveBitmap(appContext, serviceId, copy, favicon = true)) {
                    dev.heems.labdeck.ui.icons.FaviconStore.rememberHost(appContext, serviceId, host)
                }
            }
        }
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE)) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            serviceProfile(webView).serviceWorkerController.setServiceWorkerClient(ProfileWorker(gate, log))
        } else {
            ServiceWorkerControllerCompat.getInstance().setServiceWorkerClient(LanGateServiceWorkerClient(gate, log))
        }
    }
}

@SuppressLint("RequiresFeature")
@RequiresFeature(name = WebViewFeature.MULTI_PROFILE, enforcement = "androidx.webkit.WebViewFeature#isFeatureSupported")
private fun applyServiceProfile(webView: WebView, serviceId: String) {
    WebViewCompat.setProfile(webView, "svc-$serviceId")
}

@SuppressLint("RequiresFeature")
@RequiresFeature(name = WebViewFeature.MULTI_PROFILE, enforcement = "androidx.webkit.WebViewFeature#isFeatureSupported")
private fun serviceProfile(webView: WebView) = WebViewCompat.getProfile(webView)
