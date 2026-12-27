package dev.heems.labdeck.export

import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.data.DeviceEntity
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.data.SettingsStore
import dev.heems.labdeck.data.TrustedCaEntity
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.loadCertificate
import dev.heems.labdeck.net.tls.sha256Hex
import dev.heems.labdeck.security.SecretBox
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExportCaImportTest {
    @Test
    fun importedCaMetadataIsRecomputedAndPinIdsAreRemapped() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val settings = SettingsStore(context)
        val secrets = SecretBox(context)
        val pem = javaClass.getResource("/fixtures/tls/evilca_root.crt.pem")!!.readText()
        val cert = loadCertificate(pem.encodeToByteArray())
        val der = Base64.encodeToString(cert.encoded, Base64.NO_WRAP)
        val payload = """
            {"format":"labdeck-export","schemaVersion":1,"services":[],
             "devices":[{"id":"pc","name":"PC","host":"nas.example.lab","checkType":"TCP","actions":""}],
             "caCerts":[{"label":"Lab","subject":"forged","sha256":"00","isRoot":false,"der":"$der","notAfter":1,"addedAt":1}],
             "pins":[{"host":"nas.example.lab","port":443,"mode":"LOCAL_CA","caSha256":"${sha256Hex(cert.encoded)}","subject":"x","issuer":"y","notBefore":0,"notAfter":0,"allowExpired":false,"approvedAt":0}]}
        """.trimIndent().encodeToByteArray()
        ExportStore.replace(database, settings, secrets, payload, LanGate(resolver = { listOf("192.168.1.20") }))
        val stored = database.trustedCas().list().single()
        assertEquals(sha256Hex(cert.encoded), stored.sha256)
        assertEquals(cert.subjectX500Principal.name, stored.subject)
        assertTrue(stored.isRoot)
        assertEquals(stored.id, database.pins().list().single().caId)
        assertEquals("nas.example.lab", database.devices().list().single().host)
        database.close()
    }

    @Test
    fun anOlderExportWithEmptyDevicesDoesNotDeleteCurrentDevices() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val settings = SettingsStore(context)
        val secrets = SecretBox(context)
        database.devices().upsert(DeviceEntity(id = "keep", name = "Keep", host = "nas.example.lab", checkType = "TCP"))
        database.trustedCas().upsert(
            TrustedCaEntity(label = "Keep", subject = "Keep", sha256 = "abc", isRoot = true, der = byteArrayOf(1), notAfter = 1, addedAt = 1),
        )
        val payload = """{"format":"labdeck-export","schemaVersion":1,"services":[],"devices":[],"caCerts":[],"pins":[]}""".encodeToByteArray()
        ExportStore.replace(database, settings, secrets, payload, LanGate())
        assertEquals("keep", database.devices().list().single().id)
        assertEquals("Keep", database.trustedCas().list().single().label)
        database.close()
    }

    @Test
    fun aPublicDeviceHostIsNotImported() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val payload = """{"format":"labdeck-export","schemaVersion":1,"services":[],"devices":[{"id":"x","name":"X","host":"example.com","checkType":"TCP","actions":""}],"pins":[]}""".encodeToByteArray()
        database.devices().upsert(dev.heems.labdeck.data.DeviceEntity(id = "keep", name = "Keep", host = "nas.example.lab", checkType = "TCP"))
        ExportStore.replace(database, SettingsStore(context), SecretBox(context), payload, LanGate())
        assertEquals("keep", database.devices().list().single().id)
        assertEquals(1, ExportStore.skippedDevices(payload, LanGate()))
        assertTrue(ExportStore.skippedDeviceNotes(payload, LanGate()).single().startsWith("example.com ("))
        database.close()
    }

    @Test
    fun aLegacyPinCaIdIsRemappedWhenTheExportIncludesTheCaId() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val pem = javaClass.getResource("/fixtures/tls/evilca_root.crt.pem")!!.readText()
        val cert = loadCertificate(pem.encodeToByteArray())
        val der = Base64.encodeToString(cert.encoded, Base64.NO_WRAP)
        val payload = """
            {"format":"labdeck-export","schemaVersion":1,"services":[],
             "caCerts":[{"id":7,"label":"Lab","subject":"x","sha256":"00","isRoot":true,"der":"$der","notAfter":1,"addedAt":1}],
             "pins":[{"host":"nas.example.lab","port":443,"mode":"LOCAL_CA","caId":7,"subject":"x","issuer":"y","notBefore":0,"notAfter":0,"allowExpired":false,"approvedAt":0}]}
        """.trimIndent().encodeToByteArray()
        ExportStore.replace(database, SettingsStore(context), SecretBox(context), payload, LanGate(resolver = { listOf("192.168.1.20") }))
        val stored = database.trustedCas().list().single()
        assertEquals(stored.id, database.pins().list().single().caId)
        database.close()
    }

    @Test
    fun a61d4ecePinWithoutACaIdListImportsWithoutACaLink() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val pem = javaClass.getResource("/fixtures/tls/evilca_root.crt.pem")!!.readText()
        val cert = loadCertificate(pem.encodeToByteArray())
        val der = Base64.encodeToString(cert.encoded, Base64.NO_WRAP)
        val payload = """
            {"format":"labdeck-export","schemaVersion":1,"services":[],
             "caCerts":[{"label":"Lab","subject":"x","sha256":"00","isRoot":true,"der":"$der","notAfter":1,"addedAt":1}],
             "pins":[{"host":"nas.example.lab","port":443,"mode":"LOCAL_CA","caId":7,"subject":"x","issuer":"y","notBefore":0,"notAfter":0,"allowExpired":false,"approvedAt":0}]}
        """.trimIndent().encodeToByteArray()
        ExportStore.replace(database, SettingsStore(context), SecretBox(context), payload, LanGate(resolver = { listOf("192.168.1.20") }))
        assertEquals(null, database.pins().list().single().caId)
        database.close()
    }

    @Test
    fun anImportedLanFailureSetsNeedsAttentionWithoutChangingTheName() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val payload = """
            {"format":"labdeck-export","schemaVersion":1,
             "services":[{"id":"bad","name":"Public","group":"Server","url":"https://example.com/","iconKey":"","checkType":"HTTP"}],
             "pins":[]}
        """.trimIndent().encodeToByteArray()
        ExportStore.replace(database, SettingsStore(context), SecretBox(context), payload, LanGate())
        val stored = database.services().list().single()
        assertEquals("Public", stored.name)
        assertEquals(true, stored.needsAttention)
        assertEquals(true, stored.muted)
        database.close()
    }
}
