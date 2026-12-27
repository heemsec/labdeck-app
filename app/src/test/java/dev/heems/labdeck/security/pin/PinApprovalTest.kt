package dev.heems.labdeck.security.pin

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.failureFor
import dev.heems.labdeck.integrations.failureText
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.MismatchReason
import dev.heems.labdeck.net.tls.ObservedCert
import dev.heems.labdeck.net.tls.PinException
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.TrustDecision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PinApprovalTest {
    private val now = 1_700_000_000_000L
    private val first = "AA".repeat(32)
    private val second = "BB".repeat(32)

    @Test
    fun aDifferentCertificateIsNotApprovedInPlace() {
        val existing = pin(first)
        val decision = approvalFor(existing, observed(second), allowExpired = true, now)
        assertTrue(decision is PinApproval.NeedsRepin)
        assertEquals(first, (decision as PinApproval.NeedsRepin).existing.certSha256)
    }

    @Test
    fun expiredAndNotYetValidCertificatesAreRefusedUntilTheUserAllowsThem() {
        val expired = approvalFor(null, observed(first, notBefore = now - 20, notAfter = now - 10), false, now)
        assertEquals("This certificate is expired.", (expired as PinApproval.Refused).reason)
        val early = approvalFor(null, observed(first, notBefore = now + 10, notAfter = now + 20), false, now)
        assertEquals("This certificate is not valid yet.", (early as PinApproval.Refused).reason)
        assertTrue(approvalFor(null, observed(first, notBefore = now - 10, notAfter = now + 10), false, now) is PinApproval.Saved)
        assertTrue(approvalFor(null, observed(first, notBefore = now - 20, notAfter = now - 10), true, now) is PinApproval.Saved)
    }

    @Test
    fun approveLeavesTheSavedPinAndRepinReplacesIt() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        try {
            val pins = PinRepository(database.pins(), database.pinEvents(), CoroutineScope(Dispatchers.Unconfined))
            val key = HostKey.of("nas.example.lab", 443)
            assertTrue(pins.approve(key, observed(first), PinMode.LEAF, allowExpired = true) is PinApproval.Saved)
            val secondRepo = PinRepository(database.pins(), database.pinEvents(), CoroutineScope(Dispatchers.Unconfined))
            val refused = secondRepo.approve(key, observed(second), PinMode.LEAF, allowExpired = true)
            assertTrue(refused is PinApproval.NeedsRepin)
            assertEquals(first, database.pins().get(key.host, key.port)?.certSha256)
            assertTrue(secondRepo.repin(key, observed(second), allowExpired = true) is PinApproval.Saved)
            assertTrue(secondRepo.repin(HostKey.of("missing.example.lab", 443), observed(second)) is PinApproval.Refused)
            assertEquals(second, database.pins().get(key.host, key.port)?.certSha256)
        } finally {
            database.close()
        }
    }

    @Test
    fun failureTextSeparatesAMissingPinFromAChangedCertificate() {
        val observed = observed(second)
        val missing = PinException(
            TrustDecision.NeedsApproval(observed, listOf(observed), setOf(PinMode.LEAF), PinMode.LEAF, expired = false, nameMismatch = false),
        )
        val changed = PinException(TrustDecision.Mismatch(pin(first), observed, sameKey = false, MismatchReason.DIFFERENT_CERT))
        assertEquals(CallFailure.NO_PIN, failureFor(missing))
        assertEquals(CallFailure.CERT_CHANGED, failureFor(changed))
        assertTrue(failureText(CallFailure.NO_PIN).contains("No saved certificate"))
        assertTrue(failureText(CallFailure.CERT_CHANGED).contains("certificate changed"))
    }

    private fun observed(sha: String, notBefore: Long = now - 10, notAfter: Long = now + 10) = ObservedCert(
        certSha256 = sha,
        spkiSha256 = sha,
        subject = "CN=nas.example.lab",
        issuer = "CN=nas.example.lab",
        sans = emptyList(),
        notBefore = notBefore,
        notAfter = notAfter,
        selfSigned = true,
        der = ByteArray(0),
    )

    private fun pin(sha: String) = CertPinEntity(
        host = "nas.example.lab",
        port = 443,
        mode = PinMode.LEAF.name,
        certSha256 = sha,
        spkiSha256 = sha,
        subject = "CN=nas.example.lab",
        issuer = "CN=nas.example.lab",
        notBefore = now - 10,
        notAfter = now + 10,
        allowExpired = false,
        approvedAt = now,
    )
}
