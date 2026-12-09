package dev.heems.labdeck.ui.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.io.File
import java.io.InputStream

const val FAVICON_BYTE_CAP = 256 * 1024
private const val ICON_EDGE_CAP = 512

/**
 * Icons stay on the device. User images and cached favicons are files, never Room blobs,
 * and the backup rules already exclude the files domain.
 */
object FaviconStore {
    fun userFile(context: Context, serviceId: String): File =
        File(context.filesDir, "service-icons/$serviceId.png")

    fun faviconFile(context: Context, serviceId: String): File =
        File(context.filesDir, "favicons/$serviceId.png")

    private fun hostFile(context: Context, serviceId: String): File =
        File(context.filesDir, "favicons/$serviceId.host")

    fun clear(context: Context, serviceId: String) {
        userFile(context, serviceId).delete()
        clearFavicon(context, serviceId)
    }

    fun clearFavicon(context: Context, serviceId: String) {
        faviconFile(context, serviceId).delete()
        hostFile(context, serviceId).delete()
    }

    fun rememberHost(context: Context, serviceId: String, host: String) {
        val file = hostFile(context, serviceId)
        file.parentFile?.mkdirs()
        file.writeText(host)
    }

    fun faviconHostMatches(context: Context, serviceId: String, serviceUrl: String): Boolean {
        val stored = hostFile(context, serviceId).takeIf { it.isFile }?.readText()?.trim().orEmpty()
        if (stored.isEmpty()) return false
        val service = dev.heems.labdeck.net.tls.HostKey.from(serviceUrl) ?: return false
        return stored.equals(service.host, ignoreCase = true)
    }

    fun saveBitmap(context: Context, serviceId: String, bitmap: Bitmap, favicon: Boolean): Boolean {
        if (bitmap.width < 32 || bitmap.height < 32) return false
        if (bitmap.width > ICON_EDGE_CAP || bitmap.height > ICON_EDGE_CAP) return false
        val size = 192.coerceAtMost(maxOf(bitmap.width, bitmap.height))
        val scale = size.toFloat() / maxOf(bitmap.width, bitmap.height)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val file = if (favicon) faviconFile(context, serviceId) else userFile(context, serviceId)
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
        return true
    }

    fun saveBytes(context: Context, serviceId: String, bytes: ByteArray, host: String): Boolean {
        if (bytes.size > FAVICON_BYTE_CAP) return false
        val bitmap = decodeLanIcon(bytes) ?: return false
        if (!saveBitmap(context, serviceId, bitmap, favicon = true)) return false
        rememberHost(context, serviceId, host)
        return true
    }

    suspend fun fetch(client: OkHttpClient, pageUrl: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        val favicon = faviconUrl(pageUrl) ?: return@withContext Result.failure(IllegalArgumentException("That address has no host."))
        val call = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
        try {
            call.newCall(Request.Builder().url(favicon).header("Accept", "image/png,image/*,*/*").build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("The service did not return an icon (${response.code})."))
                }
                val body = response.body
                val bytes = readCapped(body.contentLength(), body.byteStream(), FAVICON_BYTE_CAP)
                    ?: return@withContext Result.failure(IllegalStateException("Icon is larger than 256 KB."))
                Result.success(bytes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

fun faviconUrl(pageUrl: String): String? {
    val base = pageUrl.substringBefore('?').substringBefore('#')
    if ("://" !in base) return null
    val root = base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/')
    if (root.endsWith("://")) return null
    return "$root/favicon.ico"
}

/** Stops once the body passes [cap]. A declared Content-Length over the cap is refused before reading. */
fun readCapped(contentLength: Long, stream: InputStream, cap: Int = FAVICON_BYTE_CAP): ByteArray? {
    if (contentLength > cap) return null
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        total += read
        if (total > cap) return null
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/** PNG, JPEG, GIF, WebP, or the image named by an ICO directory entry. SVG and HTML are rejected. */
fun decodeLanIcon(bytes: ByteArray): Bitmap? {
    if (bytes.size < 8) return null
    if (bytes[0] == '<'.code.toByte()) return null
    val text = bytes.take(64).toByteArray().decodeToString().lowercase()
    if ("<svg" in text || "<?xml" in text || "<html" in text) return null
    val payload = if (isIco(bytes)) icoPayload(bytes) ?: return null else bytes
    if (payload.size < 8) return null
    val png = pngDimensions(payload)
    if (png != null && (png.first > ICON_EDGE_CAP || png.second > ICON_EDGE_CAP)) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(payload, 0, payload.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    if (bounds.outWidth > ICON_EDGE_CAP || bounds.outHeight > ICON_EDGE_CAP) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = iconSampleSize(bounds.outWidth, bounds.outHeight, 192)
    }
    return BitmapFactory.decodeByteArray(payload, 0, payload.size, options)
}

/** User-chosen images are sampled down. Edges over 8192 px are refused before the pixels are allocated. */
fun decodeUserImage(bytes: ByteArray): Bitmap? {
    if (bytes.size < 8 || bytes[0] == '<'.code.toByte()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    if (bounds.outWidth > 8192 || bounds.outHeight > 8192) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = iconSampleSize(bounds.outWidth, bounds.outHeight, 192)
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

fun iconSampleSize(width: Int, height: Int, target: Int): Int {
    var sample = 1
    var wide = width
    var high = height
    while (wide / 2 >= target || high / 2 >= target) {
        wide /= 2
        high /= 2
        sample *= 2
    }
    return sample
}

fun pngDimensions(bytes: ByteArray, offset: Int = 0): Pair<Int, Int>? {
    if (offset < 0 || offset + 24 > bytes.size) return null
    if (bytes[offset] != 0x89.toByte() || bytes[offset + 1] != 0x50.toByte() ||
        bytes[offset + 2] != 0x4E.toByte() || bytes[offset + 3] != 0x47.toByte()
    ) {
        return null
    }
    val ihdr = offset + 12
    if (bytes[ihdr] != 'I'.code.toByte() || bytes[ihdr + 1] != 'H'.code.toByte() ||
        bytes[ihdr + 2] != 'D'.code.toByte() || bytes[ihdr + 3] != 'R'.code.toByte()
    ) {
        return null
    }
    val width = be32(bytes, ihdr + 4)
    val height = be32(bytes, ihdr + 8)
    if (width <= 0 || height <= 0) return null
    return width to height
}

/** Bytes of the largest directory entry. A PNG signature elsewhere in the file is ignored. */
fun icoPayload(bytes: ByteArray): ByteArray? {
    val entries = icoEntries(bytes)
    val chosen = entries.maxWithOrNull(compareBy<IcoEntry> { if (it.png) 1 else 0 }.thenBy { it.width * it.height })
        ?: return null
    return bytes.copyOfRange(chosen.offset, chosen.offset + chosen.size)
}

data class IcoEntry(val width: Int, val height: Int, val size: Int, val offset: Int, val png: Boolean)

fun icoEntries(bytes: ByteArray): List<IcoEntry> {
    if (!isIco(bytes) || bytes.size < 6) return emptyList()
    val count = u16(bytes, 4)
    if (count <= 0 || 6 + count * 16 > bytes.size) return emptyList()
    return buildList {
        for (index in 0 until count) {
            val base = 6 + index * 16
            val width = bytes[base].toInt() and 0xff
            val height = bytes[base + 1].toInt() and 0xff
            val size = u32(bytes, base + 8)
            val offset = u32(bytes, base + 12)
            if (size <= 0 || offset < 0 || offset > bytes.size || size > bytes.size - offset) continue
            val png = offset + 8 <= bytes.size &&
                bytes[offset] == 0x89.toByte() && bytes[offset + 1] == 0x50.toByte() &&
                bytes[offset + 2] == 0x4E.toByte() && bytes[offset + 3] == 0x47.toByte()
            add(IcoEntry(if (width == 0) 256 else width, if (height == 0) 256 else height, size, offset, png))
        }
    }
}

object IconCaptureQueue {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "labdeck-icon").apply { isDaemon = true }
    }

    fun submit(block: () -> Unit) {
        executor.execute(block)
    }
}

private fun isIco(bytes: ByteArray): Boolean =
    bytes.size >= 6 && bytes[0] == 0.toByte() && bytes[1] == 0.toByte() && bytes[2] == 1.toByte() && bytes[3] == 0.toByte()

private fun u16(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

private fun be32(bytes: ByteArray, offset: Int): Int =
    ((bytes[offset].toInt() and 0xff) shl 24) or
        ((bytes[offset + 1].toInt() and 0xff) shl 16) or
        ((bytes[offset + 2].toInt() and 0xff) shl 8) or
        (bytes[offset + 3].toInt() and 0xff)

private fun u32(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xff) or
        ((bytes[offset + 1].toInt() and 0xff) shl 8) or
        ((bytes[offset + 2].toInt() and 0xff) shl 16) or
        ((bytes[offset + 3].toInt() and 0xff) shl 24)
