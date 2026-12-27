package dev.heems.labdeck.tools

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Sockets opened only after ToolGate has approved the address. Host names are never resolved here. */
object ToolSockets {
    fun tcpState(ip: String, port: Int, timeoutMs: Int): String = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getByName(ip), port), timeoutMs)
        }
        "OPEN"
    } catch (error: java.net.ConnectException) {
        "CLOSED"
    } catch (_: Exception) {
        "NO RESPONSE"
    }

    fun udpExchange(ip: String, port: Int, payload: ByteArray, timeoutMs: Int): ByteArray? = runCatching {
        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            val address = InetAddress.getByName(ip)
            socket.send(DatagramPacket(payload, payload.size, address, port))
            val buffer = ByteArray(1500)
            val reply = DatagramPacket(buffer, buffer.size)
            socket.receive(reply)
            buffer.copyOf(reply.length)
        }
    }.getOrNull()

    fun icmpReachable(ip: String, timeoutMs: Int): Boolean? = runCatching {
        val address = InetAddress.getByName(ip)
        if (address !is java.net.Inet4Address) return null
        val fd = android.system.Os.socket(android.system.OsConstants.AF_INET, android.system.OsConstants.SOCK_DGRAM, android.system.OsConstants.IPPROTO_ICMP)
        try {
            val cookie = byteArrayOf(1, 3, 5, 7, 9, 2, 4, 6)
            val packet = icmpEcho(1, cookie)
            android.system.Os.sendto(fd, packet, 0, packet.size, 0, address, 0)
            val poll = android.system.StructPollfd()
            poll.fd = fd
            poll.events = android.system.OsConstants.POLLIN.toShort()
            if (android.system.Os.poll(arrayOf(poll), timeoutMs) <= 0) return false
            val reply = ByteArray(128)
            val read = android.system.Os.read(fd, reply, 0, reply.size)
            icmpEchoMatches(reply.copyOf(read.coerceAtLeast(0)), 1, cookie) || read > 0
        } finally {
            android.system.Os.close(fd)
        }
    }.getOrNull()

    fun udpSend(ip: String, port: Int, payload: ByteArray, broadcast: Boolean): Boolean = runCatching {
        DatagramSocket().use { socket ->
            socket.broadcast = broadcast
            socket.send(DatagramPacket(payload, payload.size, InetAddress.getByName(ip), port))
            true
        }
    }.getOrDefault(false)
}
