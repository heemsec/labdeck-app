package dev.heems.labdeck.security.pin

import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.PinEventEntity
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ObservedCert
import dev.heems.labdeck.net.tls.PinMode

object PinRecords {
    fun approve(key: HostKey, observed: ObservedCert, mode: PinMode, allowExpired: Boolean, now: Long): Pair<CertPinEntity, PinEventEntity> {
        val pin = pin(key, observed, mode, allowExpired, now, caId = null)
        return pin to event(key, now, "APPROVED", null, observed.certSha256)
    }

    fun renew(pin: CertPinEntity, observed: ObservedCert, now: Long): Pair<CertPinEntity, PinEventEntity> {
        val updated = pin.copy(
            certSha256 = observed.certSha256,
            spkiSha256 = observed.spkiSha256,
            subject = observed.subject,
            issuer = observed.issuer,
            notBefore = observed.notBefore,
            notAfter = observed.notAfter,
        )
        val key = HostKey.of(pin.host, pin.port)
        return updated to event(key, now, "AUTO_RENEWED_SAME_KEY", pin.certSha256, observed.certSha256)
    }

    fun repin(pin: CertPinEntity, observed: ObservedCert, now: Long, allowExpired: Boolean = false): Pair<CertPinEntity, PinEventEntity> {
        val updated = pin.copy(
            mode = PinMode.LEAF.name,
            certSha256 = observed.certSha256,
            spkiSha256 = observed.spkiSha256,
            subject = observed.subject,
            issuer = observed.issuer,
            notBefore = observed.notBefore,
            notAfter = observed.notAfter,
            allowExpired = allowExpired,
            approvedAt = now,
        )
        val key = HostKey.of(pin.host, pin.port)
        return updated to event(key, now, "REPINNED", pin.certSha256, observed.certSha256)
    }

    private fun pin(key: HostKey, observed: ObservedCert, mode: PinMode, allowExpired: Boolean, now: Long, caId: Long?) =
        CertPinEntity(
            host = key.host,
            port = key.port,
            mode = mode.name,
            certSha256 = observed.certSha256,
            spkiSha256 = observed.spkiSha256,
            subject = observed.subject,
            issuer = observed.issuer,
            notBefore = observed.notBefore,
            notAfter = observed.notAfter,
            allowExpired = allowExpired,
            approvedAt = now,
            caId = caId,
        )

    private fun event(key: HostKey, now: Long, action: String, old: String?, new: String?) = PinEventEntity(
        host = key.host,
        port = key.port,
        at = now,
        action = action,
        oldSha256 = old,
        newSha256 = new,
    )
}
