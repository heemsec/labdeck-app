package dev.heems.labdeck.security.pin

import dev.heems.labdeck.data.CertPinDao
import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.PinEventDao
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ObservedCert
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.net.tls.digestsEqual
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PinRepository(
    private val pins: CertPinDao,
    private val events: PinEventDao,
    scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onRenewed: (HostKey) -> Unit = {},
) {
    private val _snapshot = MutableStateFlow<Map<HostKey, CertPinEntity>>(emptyMap())
    val snapshot: StateFlow<Map<HostKey, CertPinEntity>> = _snapshot
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version

    init {
        scope.launch {
            pins.observeAll().collect { rows ->
                _snapshot.value = rows.associateBy { HostKey.of(it.host, it.port) }
            }
        }
    }

    fun peek(key: HostKey): CertPinEntity? = _snapshot.value[key]

    fun dropMemory() {
        _snapshot.value = emptyMap()
        _version.value += 1
    }

    suspend fun approve(key: HostKey, observed: ObservedCert, mode: PinMode, allowExpired: Boolean): PinApproval {
        val existing = peek(key) ?: pins.get(key.host, key.port)
        val decision = approvalFor(existing, observed, allowExpired, clock())
        if (decision !is PinApproval.Saved) return decision
        val (pin, event) = PinRecords.approve(key, observed, mode, allowExpired, clock())
        pins.upsert(pin)
        events.insert(event)
        remember(key, pin)
        return PinApproval.Saved
    }

    suspend fun renew(decision: TrustDecision.RenewedSameKey) {
        val (pin, event) = PinRecords.renew(decision.pin, decision.observed, clock())
        pins.upsert(pin)
        events.insert(event)
        val key = HostKey.of(pin.host, pin.port)
        remember(key, pin)
        onRenewed(key)
    }

    suspend fun repin(key: HostKey, observed: ObservedCert, allowExpired: Boolean = false): PinApproval {
        val existing = peek(key) ?: pins.get(key.host, key.port)
            ?: return PinApproval.Refused("No saved certificate to replace.")
        if (!observed.currentlyValid(clock()) && !allowExpired) {
            val reason = if (clock() < observed.notBefore) "This certificate is not valid yet." else "This certificate is expired."
            return PinApproval.Refused(reason)
        }
        val (pin, event) = PinRecords.repin(existing, observed, clock(), allowExpired)
        pins.upsert(pin)
        events.insert(event)
        remember(key, pin)
        return PinApproval.Saved
    }

    suspend fun remove(key: HostKey) {
        val previous = peek(key)
        pins.delete(key.host, key.port)
        events.insert(
            dev.heems.labdeck.data.PinEventEntity(
                host = key.host,
                port = key.port,
                at = clock(),
                action = "REMOVED",
                oldSha256 = previous?.certSha256,
                newSha256 = null,
            ),
        )
        _snapshot.value = _snapshot.value - key
        _version.value += 1
    }

    private fun remember(key: HostKey, pin: CertPinEntity) {
        _snapshot.value = _snapshot.value + (key to pin)
        _version.value += 1
    }
}

sealed class PinApproval {
    data object Saved : PinApproval()
    data class NeedsRepin(val existing: CertPinEntity) : PinApproval()
    data class Refused(val reason: String) : PinApproval()
}

/** A different certificate is never written here. The caller uses the mismatch path and [PinRepository.repin]. */
fun approvalFor(existing: CertPinEntity?, observed: ObservedCert, allowExpired: Boolean, now: Long): PinApproval {
    if (existing != null && !digestsEqual(existing.certSha256, observed.certSha256)) {
        return PinApproval.NeedsRepin(existing)
    }
    if (!observed.currentlyValid(now) && !allowExpired) {
        val reason = if (now < observed.notBefore) "This certificate is not valid yet." else "This certificate is expired."
        return PinApproval.Refused(reason)
    }
    return PinApproval.Saved
}
