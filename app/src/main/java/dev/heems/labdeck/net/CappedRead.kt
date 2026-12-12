package dev.heems.labdeck.net

import java.io.ByteArrayOutputStream
import java.io.InputStream

const val DEFAULT_READ_CAP = 256 * 1024

/** Stops once the body passes [cap]. A declared Content-Length over the cap is refused before reading. */
fun readCapped(contentLength: Long, stream: InputStream, cap: Int = DEFAULT_READ_CAP): ByteArray? {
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
