package dev.heems.labdeck.security.pin

import dev.heems.labdeck.data.CertPinDao
import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.PinEventDao
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ObservedCert
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.TrustDecision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PinRepository(
    private val pins: CertPinDao,
    private val events: PinEventDao,
    scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onRenewed: (String) -> Unit = {},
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

    suspend fun approve(key: HostKey, observed: ObservedCert, mode: PinMode, allowExpired: Boolean) {
        val (pin, event) = PinRecords.approve(key, observed, mode, allowExpired, clock())
        pins.upsert(pin)
        events.insert(event)
        _version.value += 1
    }

    suspend fun renew(decision: TrustDecision.RenewedSameKey) {
        val (pin, event) = PinRecords.renew(decision.pin, decision.observed, clock())
        pins.upsert(pin)
        events.insert(event)
        _version.value += 1
        onRenewed(decision.pin.host)
    }

    suspend fun repin(key: HostKey, observed: ObservedCert) {
        val existing = peek(key) ?: return
        val (pin, event) = PinRecords.repin(existing, observed, clock())
        pins.upsert(pin)
        events.insert(event)
        _version.value += 1
    }

    suspend fun remove(key: HostKey) {
        pins.delete(key.host, key.port)
        events.insert(
            dev.heems.labdeck.data.PinEventEntity(
                host = key.host,
                port = key.port,
                at = clock(),
                action = "REMOVED",
                oldSha256 = peek(key)?.certSha256,
                newSha256 = null,
            ),
        )
        _version.value += 1
    }
}
