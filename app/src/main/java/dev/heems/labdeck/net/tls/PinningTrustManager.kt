package dev.heems.labdeck.net.tls

import dev.heems.labdeck.data.CertPinEntity
import android.annotation.SuppressLint
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

@SuppressLint("CustomX509TrustManager")
class PinningTrustManager(
    private val key: HostKey,
    private val pin: () -> CertPinEntity?,
    private val evaluator: TrustEvaluator,
    private val onRenewed: (TrustDecision.RenewedSameKey) -> Unit,
) : X509TrustManager {
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        if (chain.isEmpty()) throw CertificateException("empty chain")
        when (val decision = evaluator.evaluate(key, pin(), chain.toList())) {
            is TrustDecision.Trusted -> Unit
            is TrustDecision.RenewedSameKey -> onRenewed(decision)
            else -> throw PinException(decision)
        }
    }

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
        throw CertificateException("no client auth")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
