package dev.heems.labdeck.ui.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Icons stay on the device. User images and cached favicons are files, never Room blobs,
 * and the backup rules already exclude the files domain.
 */
object FaviconStore {
    fun userFile(context: Context, serviceId: String): File =
        File(context.filesDir, "service-icons/$serviceId.png")

    fun faviconFile(context: Context, serviceId: String): File =
        File(context.filesDir, "favicons/$serviceId.png")

    fun clear(context: Context, serviceId: String) {
        userFile(context, serviceId).delete()
        faviconFile(context, serviceId).delete()
    }

    fun saveBitmap(context: Context, serviceId: String, bitmap: Bitmap, favicon: Boolean): Boolean {
        if (bitmap.width < 32 || bitmap.height < 32) return false
        if (bitmap.width > 512 || bitmap.height > 512) return false
        val size = 192.coerceAtMost(maxOf(bitmap.width, bitmap.height))
        val scale = size.toFloat() / maxOf(bitmap.width, bitmap.height)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        } else {
            bitmap
        }
        val file = if (favicon) faviconFile(context, serviceId) else userFile(context, serviceId)
        file.parentFile?.mkdirs()
        file.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return true
    }

    fun saveBytes(context: Context, serviceId: String, bytes: ByteArray): Boolean {
        if (bytes.size > 256 * 1024) return false
        val bitmap = decodeLanIcon(bytes) ?: return false
        return saveBitmap(context, serviceId, bitmap, favicon = true)
    }

    suspend fun fetch(client: OkHttpClient, pageUrl: String): ByteArray? {
        val favicon = pageUrl.substringBefore('?').substringBefore('#').let { base ->
            val root = if ("://" !in base) return null else base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/')
            "$root/favicon.ico"
        }
        val call = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
        return try {
            call.newCall(Request.Builder().url(favicon).header("Accept", "image/png,image/*,*/*").build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body.bytes()
                if (body.size > 256 * 1024) null else body
            }
        } catch (_: Exception) {
            null
        }
    }
}

/** PNG, JPEG, GIF, WebP, or a PNG stored inside an ICO. SVG and HTML are rejected. */
fun decodeLanIcon(bytes: ByteArray): Bitmap? {
    if (bytes.size < 8) return null
    if (bytes[0] == '<'.code.toByte()) return null
    val text = bytes.take(64).toByteArray().decodeToString().lowercase()
    if ("<svg" in text || "<?xml" in text) return null
    if (bytes[0] == 0.toByte() && bytes[1] == 0.toByte() && bytes[2] == 1.toByte() && bytes[3] == 0.toByte()) {
        val png = indexOfPng(bytes)
        if (png < 0) return null
        return BitmapFactory.decodeByteArray(bytes, png, bytes.size - png)
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}

private fun indexOfPng(bytes: ByteArray): Int {
    val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
    for (i in 0..bytes.size - 4) {
        if (bytes[i] == sig[0] && bytes[i + 1] == sig[1] && bytes[i + 2] == sig[2] && bytes[i + 3] == sig[3]) return i
    }
    return -1
}
