package dev.heems.labdeck.ui.icons

import dev.heems.labdeck.net.readCapped
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class FaviconSafetyTest {
    @Test
    fun declaredLengthAndStreamStopAtTheCap() {
        val huge = ByteArrayInputStream(ByteArray(10 * 1024 * 1024))
        assertNull(readCapped(10L * 1024 * 1024, huge))
        assertEquals(10 * 1024 * 1024, huge.available())
        val unknown = ByteArrayInputStream(ByteArray(300 * 1024))
        assertNull(readCapped(-1, unknown))
        assertTrue(unknown.available() > 0)
    }

    @Test
    fun oversizedPngHeaderIsRejectedBeforeDecode() {
        val bytes = ByteArray(32)
        bytes[0] = 0x89.toByte()
        bytes[1] = 0x50
        bytes[2] = 0x4E
        bytes[3] = 0x47
        bytes[12] = 'I'.code.toByte()
        bytes[13] = 'H'.code.toByte()
        bytes[14] = 'D'.code.toByte()
        bytes[15] = 'R'.code.toByte()
        put32(bytes, 16, 20_000)
        put32(bytes, 20, 20_000)
        assertEquals(20_000 to 20_000, pngDimensions(bytes))
        assertNull(decodeLanIcon(bytes))
    }

    @Test
    fun icoUsesTheDirectoryEntryNotAStrayPngSignature() {
        val bytes = ByteArray(40)
        bytes[2] = 1
        bytes[4] = 1
        bytes[6] = 16
        bytes[7] = 16
        bytes[14] = 4
        bytes[18] = 30
        bytes[22] = 0x89.toByte()
        bytes[23] = 0x50
        bytes[24] = 0x4E
        bytes[25] = 0x47
        bytes[30] = 'B'.code.toByte()
        bytes[31] = 'M'.code.toByte()
        bytes[32] = 'P'.code.toByte()
        bytes[33] = '!'.code.toByte()
        val payload = icoPayload(bytes)
        assertEquals("BMP!", payload?.decodeToString())
        assertTrue(payload != null && payload[0] != 0x89.toByte())
    }

    @Test
    fun svgAndHtmlAreRejected() {
        assertNull(decodeLanIcon("<svg xmlns='http://www.w3.org/2000/svg'></svg>".encodeToByteArray()))
        assertNull(decodeLanIcon("<html><body>no</body></html>".encodeToByteArray()))
    }

    private fun put32(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr 24).toByte()
        bytes[offset + 1] = (value ushr 16).toByte()
        bytes[offset + 2] = (value ushr 8).toByte()
        bytes[offset + 3] = value.toByte()
    }
}
