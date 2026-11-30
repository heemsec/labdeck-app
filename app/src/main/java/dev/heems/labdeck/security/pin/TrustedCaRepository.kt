package dev.heems.labdeck.security.pin

import dev.heems.labdeck.data.TrustedCaDao
import dev.heems.labdeck.data.TrustedCaEntity
import dev.heems.labdeck.net.tls.loadCertificate
import dev.heems.labdeck.net.tls.sha256Hex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.security.cert.X509Certificate

class TrustedCaRepository(
    private val dao: TrustedCaDao,
    scope: CoroutineScope,
) {
    private val rows = MutableStateFlow<List<TrustedCaEntity>>(emptyList())

    init {
        scope.launch { dao.observeAll().collect { rows.value = it } }
    }

    fun roots(): List<X509Certificate> = rows.value.filter { it.isRoot }.map { loadCertificate(it.der) }
    fun intermediates(): List<X509Certificate> = rows.value.filter { !it.isRoot }.map { loadCertificate(it.der) }

    suspend fun import(bytes: ByteArray, label: String): String? {
        val cert = loadCertificate(bytes)
        if (!isCertificateAuthority(cert)) return "That certificate is not a CA"
        dao.upsert(
            TrustedCaEntity(
                label = label.ifBlank { cert.subjectX500Principal.name },
                subject = cert.subjectX500Principal.name,
                sha256 = sha256Hex(cert.encoded),
                isRoot = cert.subjectX500Principal == cert.issuerX500Principal,
                der = cert.encoded,
                notAfter = cert.notAfter.time,
                addedAt = System.currentTimeMillis(),
            ),
        )
        return null
    }

    companion object {
        fun isCertificateAuthority(cert: X509Certificate): Boolean = cert.basicConstraints >= 0
    }
}
