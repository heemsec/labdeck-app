package dev.heems.labdeck.export

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class ExportVectorTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun readerVectorsMatch() {
        val root = json.parseToJsonElement(javaClass.getResource("/fixtures/phase7/export-vectors.json")!!.readText()).jsonObject
        var checked = 0
        root.getValue("vectors").jsonArray.forEach { element ->
            val vector = element.jsonObject
            val id = vector.getValue("id").jsonPrimitive.content
            val input = vector.getValue("input").jsonObject
            val expected = vector.getValue("expected").jsonObject
            val bytes = fileBytes(input)
            val memory = memoryOf(bytes)
            if (memory != null && memory > 65_536) return@forEach
            val read = ExportContainer.read(bytes, input.getValue("passphrase").jsonPrimitive.content)
            if (expected.getValue("ok").jsonPrimitive.content == "true") {
                val ok = read as ExportRead.Ok
                assertEquals(id, expected.getValue("plaintextSha256").jsonPrimitive.content, sha256(ok.payload))
            } else {
                assertEquals(id, expected.getValue("error").jsonPrimitive.content, (read as ExportRead.Failed).code)
            }
            checked += 1
        }
        assertTrue(checked > 20)
    }

    @Test
    fun kdfVectorsMatch() {
        val root = json.parseToJsonElement(javaClass.getResource("/fixtures/phase7/export-vectors.json")!!.readText()).jsonObject
        root.getValue("kdfVectors").jsonArray.forEach { element ->
            val vector = element.jsonObject
            val id = vector.getValue("id").jsonPrimitive.content
            val input = vector.getValue("input").jsonObject
            if (input.getValue("memoryKiB").jsonPrimitive.content.toInt() > 65_536) return@forEach
            val password = input["passwordHex"]?.jsonPrimitive?.content?.let(::hex)
                ?: hex(input.getValue("passphraseUtf8NfcHex").jsonPrimitive.content)
            val tag = ExportContainer.deriveKey(
                password = password,
                salt = hex(input.getValue("saltHex").jsonPrimitive.content),
                memoryKiB = input.getValue("memoryKiB").jsonPrimitive.content.toInt(),
                iterations = input.getValue("iterations").jsonPrimitive.content.toInt(),
                parallelism = input.getValue("parallelism").jsonPrimitive.content.toInt(),
                secret = input["secretHex"]?.jsonPrimitive?.content?.let(::hex),
                associated = input["adHex"]?.jsonPrimitive?.content?.let(::hex),
            )
            val expected = vector.getValue("expected").jsonObject
            val expectedHex = (expected["tagHex"] ?: expected.getValue("keyHex")).jsonPrimitive.content
            assertEquals(id, expectedHex, tag.joinToString("") { "%02x".format(it) })
        }
    }

    @Test
    fun writerVectorsMatchWhenTheKdfIsTheReaderFloor() {
        val root = json.parseToJsonElement(javaClass.getResource("/fixtures/phase7/export-vectors.json")!!.readText()).jsonObject
        var checked = 0
        root.getValue("writerVectors").jsonArray.forEach { element ->
            val vector = element.jsonObject
            val input = vector.getValue("input").jsonObject
            val kdf = input.getValue("kdf").jsonObject
            if (kdf.getValue("memoryKiB").jsonPrimitive.content.toInt() != 19_456) return@forEach
            if (kdf.getValue("iterations").jsonPrimitive.content.toInt() != 2) return@forEach
            val file = ExportContainer.write(
                passphrase = input.getValue("passphrase").jsonPrimitive.content,
                payload = hex(input.getValue("payloadUtf8Hex").jsonPrimitive.content),
                salt = hex(input.getValue("saltHex").jsonPrimitive.content),
                iv = hex(input.getValue("ivHex").jsonPrimitive.content),
                memoryKiB = 19_456,
                iterations = 2,
                parallelism = kdf.getValue("parallelism").jsonPrimitive.content.toInt(),
                flags = input.getValue("flags").jsonPrimitive.content.toInt(),
            )
            assertEquals(vector.getValue("id").jsonPrimitive.content, vector.getValue("expected").jsonObject.getValue("fileHex").jsonPrimitive.content, file.joinToString("") { "%02x".format(it) })
            checked += 1
        }
        assertTrue(checked > 0)
    }

    @Test
    fun writerVectorsMatchAtTheDefaultParameters() {
        val root = json.parseToJsonElement(javaClass.getResource("/fixtures/phase7/export-vectors.json")!!.readText()).jsonObject
        var checked = 0
        root.getValue("writerVectors").jsonArray.forEach { element ->
            val vector = element.jsonObject
            val input = vector.getValue("input").jsonObject
            val kdf = input.getValue("kdf").jsonObject
            if (kdf.getValue("memoryKiB").jsonPrimitive.content.toInt() != 65_536) return@forEach
            val file = ExportContainer.write(
                passphrase = input.getValue("passphrase").jsonPrimitive.content,
                payload = hex(input.getValue("payloadUtf8Hex").jsonPrimitive.content),
                salt = hex(input.getValue("saltHex").jsonPrimitive.content),
                iv = hex(input.getValue("ivHex").jsonPrimitive.content),
                memoryKiB = 65_536,
                iterations = kdf.getValue("iterations").jsonPrimitive.content.toInt(),
                parallelism = kdf.getValue("parallelism").jsonPrimitive.content.toInt(),
                flags = input.getValue("flags").jsonPrimitive.content.toInt(),
            )
            assertEquals(vector.getValue("id").jsonPrimitive.content, vector.getValue("expected").jsonObject.getValue("fileHex").jsonPrimitive.content, file.joinToString("") { "%02x".format(it) })
            checked += 1
        }
        assertTrue(checked > 0)
    }

    private fun fileBytes(input: kotlinx.serialization.json.JsonObject): ByteArray {
        input["fileHex"]?.jsonPrimitive?.content?.let { return hex(it) }
        val prefix = hex(input.getValue("fileHexPrefix").jsonPrimitive.content)
        val length = input.getValue("padWithZerosToLength").jsonPrimitive.content.toInt()
        return prefix.copyOf(length)
    }

    private fun memoryOf(bytes: ByteArray): Int? {
        if (bytes.size < 18 || !bytes.copyOfRange(0, 8).contentEquals(ExportContainer.MAGIC)) return null
        return ((bytes[14].toInt() and 0xff) shl 24) or ((bytes[15].toInt() and 0xff) shl 16) or
            ((bytes[16].toInt() and 0xff) shl 8) or (bytes[17].toInt() and 0xff)
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun hex(value: String): ByteArray {
        if (value.isEmpty()) return ByteArray(0)
        return ByteArray(value.length / 2) { index -> value.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
    }
}
