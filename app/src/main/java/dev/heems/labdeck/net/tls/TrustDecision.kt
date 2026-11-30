package dev.heems.labdeck.net.tls

import dev.heems.labdeck.data.CertPinEntity
import java.security.cert.CertificateException

enum class PinMode { LEAF, LOCAL_CA, SYSTEM }

enum class MismatchReason { DIFFERENT_CERT, CA_NOT_TRUSTED, EXPIRED, NAME_MISMATCH, NO_LONGER_SYSTEM_TRUSTED }

sealed interface TrustDecision {
    data class Trusted(val mode: PinMode, val observed: ObservedCert) : TrustDecision
    data class RenewedSameKey(val pin: CertPinEntity, val observed: ObservedCert) : TrustDecision
    data class NeedsApproval(
        val observed: ObservedCert,
        val chain: List<ObservedCert>,
        val options: Set<PinMode>,
        val suggested: PinMode,
        val expired: Boolean,
        val nameMismatch: Boolean,
    ) : TrustDecision
    data class Mismatch(
        val pin: CertPinEntity,
        val observed: ObservedCert,
        val sameKey: Boolean,
        val reason: MismatchReason,
        val caLabel: String? = null,
    ) : TrustDecision
}

class PinException(val decision: TrustDecision) : CertificateException(decision.toString())

sealed interface NetError {
    data class CertMismatch(val decision: TrustDecision.Mismatch) : NetError
    data object CertNotApproved : NetError
    data class Message(val text: String) : NetError
}

fun netErrorFrom(throwable: Throwable): NetError? {
    var current: Throwable? = throwable
    while (current != null) {
        if (current is PinException) {
            return when (val decision = current.decision) {
                is TrustDecision.Mismatch -> NetError.CertMismatch(decision)
                is TrustDecision.NeedsApproval -> NetError.CertNotApproved
                is TrustDecision.RenewedSameKey -> NetError.CertMismatch(
                    TrustDecision.Mismatch(decision.pin, decision.observed, sameKey = true, MismatchReason.DIFFERENT_CERT),
                )
                is TrustDecision.Trusted -> null
            }
        }
        current = current.cause
    }
    return null
}
