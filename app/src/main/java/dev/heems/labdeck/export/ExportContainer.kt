package dev.heems.labdeck.export

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class ExportHeader(
    val formatVersion: Int,
    val flags: Int,
    val containsSecrets: Boolean,
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int,
    val salt: ByteArray,
)

sealed class ExportRead {
    data class Ok(val header: ExportHeader, val payload: ByteArray) : ExportRead()
    data class Failed(val code: String) : ExportRead()
}

object ExportContainer {
    val MAGIC = byteArrayOf(0x4c, 0x44, 0x45, 0x58, 0x50, 0x0d, 0x0a, 0x1a)
    const val MAX_FILE = 8_388_608
    private val json = Json { ignoreUnknownKeys = true }

    fun deriveKey(passphrase: String, salt: ByteArray, memoryKiB: Int, iterations: Int, parallelism: Int): ByteArray =
        deriveKey(
            Normalizer.normalize(passphrase, Normalizer.Form.NFC).toByteArray(StandardCharsets.UTF_8),
            salt,
            memoryKiB,
            iterations,
            parallelism,
        )

    fun deriveKey(
        password: ByteArray,
        salt: ByteArray,
        memoryKiB: Int,
        iterations: Int,
        parallelism: Int,
        secret: ByteArray? = null,
        associated: ByteArray? = null,
    ): ByteArray {
        val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(iterations)
            .withMemoryAsKB(memoryKiB)
            .withParallelism(parallelism)
            .withSalt(salt)
        if (secret != null) builder.withSecret(secret)
        if (associated != null) builder.withAdditional(associated)
        val generator = Argon2BytesGenerator()
        generator.init(builder.build())
        return ByteArray(32).also { generator.generateBytes(password, it) }
    }

    fun write(
        passphrase: String,
        payload: ByteArray,
        salt: ByteArray,
        iv: ByteArray,
        memoryKiB: Int,
        iterations: Int,
        parallelism: Int,
        flags: Int,
    ): ByteArray {
        val header = headerBytes(flags, memoryKiB, iterations, parallelism, salt)
        val key = deriveKey(passphrase, salt, memoryKiB, iterations, parallelism)
        return header + encrypt(key, iv, payload, header)
    }

    fun read(bytes: ByteArray, passphrase: String): ExportRead {
        if (bytes.size > MAX_FILE) return ExportRead.Failed("FILE_TOO_LARGE")
        if (bytes.size < 8) return ExportRead.Failed("TRUNCATED")
        if (!bytes.copyOfRange(0, 8).contentEquals(MAGIC)) return ExportRead.Failed("BAD_MAGIC")
        if (bytes.size < 10) return ExportRead.Failed("TRUNCATED")
        val version = u16(bytes, 8)
        if (version == 0) return ExportRead.Failed("VERSION_INVALID")
        if (version > 1) return ExportRead.Failed("VERSION_TOO_NEW")
        if (bytes.size < 40) return ExportRead.Failed("TRUNCATED")
        val kdfId = bytes[10].toInt() and 0xff
        val aeadId = bytes[11].toInt() and 0xff
        if (kdfId != 1) return ExportRead.Failed("UNSUPPORTED_KDF")
        if (aeadId != 1) return ExportRead.Failed("UNSUPPORTED_AEAD")
        val flags = u16(bytes, 12)
        if (flags and 0xfffe != 0) return ExportRead.Failed("RESERVED_FLAGS_SET")
        val memory = intAt(bytes, 14)
        val iterations = intAt(bytes, 18)
        val parallelism = bytes[22].toInt() and 0xff
        val saltLength = bytes[23].toInt() and 0xff
        if (saltLength != 16) return ExportRead.Failed("MALFORMED_HEADER")
        if (memory !in 19_456..262_144 || iterations !in 2..10 || parallelism !in 1..8 || memory < 8 * parallelism) {
            return ExportRead.Failed("KDF_PARAMS_OUT_OF_RANGE")
        }
        if (bytes.size < 68) return ExportRead.Failed("TRUNCATED")
        val salt = bytes.copyOfRange(24, 40)
        val header = bytes.copyOfRange(0, 40)
        val key = deriveKey(passphrase, salt, memory, iterations, parallelism)
        val plain = decrypt(key, bytes.copyOfRange(40, bytes.size), header) ?: return ExportRead.Failed("DECRYPT_FAILED")
        val payloadError = payloadError(plain, flags and 1 == 1)
        if (payloadError != null) return ExportRead.Failed(payloadError)
        return ExportRead.Ok(ExportHeader(version, flags, flags and 1 == 1, memory, iterations, parallelism, salt), plain)
    }

    fun payloadError(plain: ByteArray, containsSecrets: Boolean): String? {
        val text = runCatching {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(plain))
                .toString()
        }.getOrNull() ?: return "PAYLOAD_INVALID"
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return "PAYLOAD_INVALID"
        if (obj["format"]?.jsonPrimitive?.content != "labdeck-export") return "PAYLOAD_INVALID"
        val schema = obj["schemaVersion"]?.jsonPrimitive?.intOrNull ?: return "PAYLOAD_INVALID"
        if (schema > 1) return "PAYLOAD_SCHEMA_TOO_NEW"
        if (schema != 1) return "PAYLOAD_INVALID"
        for (key in listOf("groups", "services", "devices", "pins", "caCerts")) {
            if (obj[key] !is JsonArray) return "PAYLOAD_INVALID"
        }
        val secrets = obj["secrets"]
        if (containsSecrets && secrets !is JsonObject) return "PAYLOAD_INVALID"
        if (!containsSecrets && secrets != null) return "PAYLOAD_INVALID"
        return null
    }

    private fun headerBytes(flags: Int, memoryKiB: Int, iterations: Int, parallelism: Int, salt: ByteArray): ByteArray {
        val buffer = ByteBuffer.allocate(40)
        buffer.put(MAGIC)
        buffer.putShort(1)
        buffer.put(1)
        buffer.put(1)
        buffer.putShort(flags.toShort())
        buffer.putInt(memoryKiB)
        buffer.putInt(iterations)
        buffer.put(parallelism.toByte())
        buffer.put(16)
        buffer.put(salt)
        return buffer.array()
    }

    private fun encrypt(key: ByteArray, iv: ByteArray, payload: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return iv + cipher.doFinal(payload)
    }

    private fun decrypt(key: ByteArray, body: ByteArray, aad: ByteArray): ByteArray? = runCatching {
        if (body.size < 28) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, body.copyOfRange(0, 12)))
        cipher.updateAAD(aad)
        cipher.doFinal(body.copyOfRange(12, body.size))
    }.getOrNull()

    private fun u16(bytes: ByteArray, offset: Int) = ((bytes[offset].toInt() and 0xff) shl 8) or (bytes[offset + 1].toInt() and 0xff)

    private fun intAt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 24) or
            ((bytes[offset + 1].toInt() and 0xff) shl 16) or
            ((bytes[offset + 2].toInt() and 0xff) shl 8) or
            (bytes[offset + 3].toInt() and 0xff)
}
