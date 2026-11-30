package dev.heems.labdeck.net.tls

import dev.heems.labdeck.data.CertPinEntity
import java.security.cert.X509Certificate

fun interface SystemTrust {
    fun verify(chain: List<X509Certificate>, host: String): Boolean
}

class TrustEvaluator(
    private val localCa: LocalCaVerifier,
    private val system: SystemTrust,
    private val clock: () -> Long,
    private val autoAcceptSameKey: () -> Boolean,
) {
    fun evaluate(key: HostKey, pin: CertPinEntity?, chain: List<X509Certificate>): TrustDecision {
        val leaf = chain.first().toObserved()
        val observedChain = chain.map { it.toObserved() }
        if (pin == null) {
            val options = linkedSetOf(PinMode.LEAF)
            if (localCa.verify(chain, key.host) is LocalCaResult.Ok) options += PinMode.LOCAL_CA
            if (system.verify(chain, key.host)) options += PinMode.SYSTEM
            val suggested = when {
                PinMode.SYSTEM in options -> PinMode.SYSTEM
                PinMode.LOCAL_CA in options -> PinMode.LOCAL_CA
                else -> PinMode.LEAF
            }
            return TrustDecision.NeedsApproval(
                observed = leaf,
                chain = observedChain,
                options = options,
                suggested = suggested,
                expired = !leaf.currentlyValid(clock()),
                nameMismatch = !hostnameMatches(chain.first(), key.host),
            )
        }
        return when (PinMode.valueOf(pin.mode)) {
            PinMode.LEAF -> evaluateLeaf(pin, leaf)
            PinMode.LOCAL_CA -> when (val result = localCa.verify(chain, key.host)) {
                is LocalCaResult.Ok -> TrustDecision.Trusted(PinMode.LOCAL_CA, leaf)
                LocalCaResult.Expired -> TrustDecision.Mismatch(pin, leaf, false, MismatchReason.EXPIRED)
                LocalCaResult.NameMismatch -> TrustDecision.Mismatch(pin, leaf, false, MismatchReason.NAME_MISMATCH)
                else -> TrustDecision.Mismatch(pin, leaf, false, MismatchReason.CA_NOT_TRUSTED, result.toString())
            }
            PinMode.SYSTEM -> if (system.verify(chain, key.host)) {
                TrustDecision.Trusted(PinMode.SYSTEM, leaf)
            } else {
                TrustDecision.Mismatch(pin, leaf, false, MismatchReason.NO_LONGER_SYSTEM_TRUSTED)
            }
        }
    }

    private fun evaluateLeaf(pin: CertPinEntity, observed: ObservedCert): TrustDecision {
        val now = clock()
        if (digestsEqual(pin.certSha256, observed.certSha256)) {
            if (!observed.currentlyValid(now) && !pin.allowExpired) {
                return TrustDecision.Mismatch(pin, observed, sameKey = true, MismatchReason.EXPIRED)
            }
            return TrustDecision.Trusted(PinMode.LEAF, observed)
        }
        val sameKey = digestsEqual(pin.spkiSha256, observed.spkiSha256)
        if (sameKey && observed.currentlyValid(now)) {
            return if (autoAcceptSameKey()) {
                TrustDecision.RenewedSameKey(pin, observed)
            } else {
                TrustDecision.Mismatch(pin, observed, sameKey = true, MismatchReason.DIFFERENT_CERT)
            }
        }
        return TrustDecision.Mismatch(pin, observed, sameKey = sameKey, MismatchReason.DIFFERENT_CERT)
    }
}
