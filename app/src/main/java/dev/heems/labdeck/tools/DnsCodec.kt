package dev.heems.labdeck.tools

/** A small DNS message codec for A, AAAA, CNAME, PTR, SRV and TXT. */
object DnsCodec {
    fun query(name: String, type: Int, id: Int): ByteArray {
        val out = ArrayList<Byte>()
        out += (id ushr 8).toByte(); out += id.toByte()
        out += 0x01; out += 0x00
        out += 0; out += 1
        repeat(6) { out += 0 }
        writeName(out, name)
        out += (type ushr 8).toByte(); out += type.toByte()
        out += 0; out += 1
        return out.toByteArray()
    }

    fun questionName(message: ByteArray): String? = runCatching {
        if (message.size < 12) return null
        readName(message, 12).first
    }.getOrNull()

    fun answers(message: ByteArray): List<String> = runCatching {
        if (message.size < 12) return emptyList()
        val questions = ((message[4].toInt() and 0xff) shl 8) or (message[5].toInt() and 0xff)
        val count = ((message[6].toInt() and 0xff) shl 8) or (message[7].toInt() and 0xff)
        var index = 12
        repeat(questions) {
            index = readName(message, index).second + 4
        }
        val found = mutableListOf<String>()
        repeat(count) {
            val named = readName(message, index)
            index = named.second
            if (index + 10 > message.size) return found
            val type = ((message[index].toInt() and 0xff) shl 8) or (message[index + 1].toInt() and 0xff)
            val length = ((message[index + 8].toInt() and 0xff) shl 8) or (message[index + 9].toInt() and 0xff)
            val start = index + 10
            if (start + length > message.size) return found
            val text = when (type) {
                1 -> if (length == 4) (0 until 4).joinToString(".") { (message[start + it].toInt() and 0xff).toString() } else null
                28 -> if (length == 16) ipv6(message, start) else null
                5, 12 -> readName(message, start).first
                16 -> message.copyOfRange(start + 1, start + length).decodeToString()
                33 -> if (length >= 7) {
                    val priority = ((message[start].toInt() and 0xff) shl 8) or (message[start + 1].toInt() and 0xff)
                    val weight = ((message[start + 2].toInt() and 0xff) shl 8) or (message[start + 3].toInt() and 0xff)
                    val port = ((message[start + 4].toInt() and 0xff) shl 8) or (message[start + 5].toInt() and 0xff)
                    "$priority $weight $port ${readName(message, start + 6).first}"
                } else {
                    null
                }
                else -> null
            }
            if (text != null) found += text
            index = start + length
        }
        found
    }.getOrDefault(emptyList())

    private fun ipv6(message: ByteArray, start: Int): String =
        (0 until 8).joinToString(":") { group ->
            val value = ((message[start + group * 2].toInt() and 0xff) shl 8) or (message[start + group * 2 + 1].toInt() and 0xff)
            value.toString(16)
        }

    private fun writeName(out: ArrayList<Byte>, name: String) {
        name.trim('.').split('.').forEach { label ->
            require(label.length in 1..63)
            out += label.length.toByte()
            label.encodeToByteArray().forEach { out += it }
        }
        out += 0
    }

    private fun readName(message: ByteArray, start: Int): Pair<String, Int> {
        val labels = mutableListOf<String>()
        var index = start
        var jumped = false
        var next = start
        repeat(16) {
            if (index >= message.size) error("short")
            val length = message[index].toInt() and 0xff
            if (length == 0) return labels.joinToString(".") to (if (jumped) next else index + 1)
            if (length and 0xc0 == 0xc0) {
                if (index + 1 >= message.size) error("short")
                val pointer = ((length and 0x3f) shl 8) or (message[index + 1].toInt() and 0xff)
                if (!jumped) next = index + 2
                jumped = true
                index = pointer
            } else {
                if (index + 1 + length > message.size) error("short")
                labels += message.copyOfRange(index + 1, index + 1 + length).decodeToString()
                index += length + 1
            }
        }
        error("loop")
    }
}
