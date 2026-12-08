package dev.heems.labdeck.net

import java.net.IDN
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

data class GateRequest(
    val raw: String,
    val isUrl: Boolean,
    val resolvedIps: List<String> = emptyList(),
    val resolveError: Boolean = false,
    val mode: EvalMode = EvalMode.DNS,
)

/**
 * Stateless LanGate check. The order matches the v2 vectors: unwrap IPv4-mapped
 * addresses, always-deny (including fe80::/10), then VPN CIDRs, then RFC1918 and ULA.
 * A VPN CIDR cannot re-allow an always-deny address.
 */
object GateEval {
    private val strict4 = Regex("^(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$")
    private val labelRe = Regex("^[a-z0-9_]([a-z0-9_-]*[a-z0-9_])?$")
    private val schemes = setOf("http", "https", "ws", "wss")
    private val separators = setOf('\u3002', '\uFF0E', '\uFF61')

    private data class Deny(val cidr: Cidr, val code: LanReasonCode)

    private val deny: List<Deny> = listOf(
        "0.0.0.0/32" to LanReasonCode.BLOCKED_UNSPECIFIED,
        "::/128" to LanReasonCode.BLOCKED_UNSPECIFIED,
        "0.0.0.0/8" to LanReasonCode.BLOCKED_RESERVED,
        "127.0.0.0/8" to LanReasonCode.BLOCKED_LOOPBACK,
        "::1/128" to LanReasonCode.BLOCKED_LOOPBACK,
        "255.255.255.255/32" to LanReasonCode.BLOCKED_BROADCAST,
        "224.0.0.0/4" to LanReasonCode.BLOCKED_MULTICAST,
        "ff00::/8" to LanReasonCode.BLOCKED_MULTICAST,
        "169.254.0.0/16" to LanReasonCode.BLOCKED_LINK_LOCAL_V4,
        "fe80::/10" to LanReasonCode.BLOCKED_LINK_LOCAL_V6,
        "240.0.0.0/4" to LanReasonCode.BLOCKED_RESERVED,
        "fec0::/10" to LanReasonCode.BLOCKED_RESERVED,
        "64:ff9b::/96" to LanReasonCode.BLOCKED_TRANSITION_PREFIX,
        "64:ff9b:1::/48" to LanReasonCode.BLOCKED_TRANSITION_PREFIX,
        "2002::/16" to LanReasonCode.BLOCKED_TRANSITION_PREFIX,
        "2001::/32" to LanReasonCode.BLOCKED_TRANSITION_PREFIX,
        "::/96" to LanReasonCode.BLOCKED_TRANSITION_PREFIX,
    ).map { (text, code) -> Deny(checkNotNull(Cidr.parse(text)), code) }

    private val private4 = listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16").map { checkNotNull(Cidr.parse(it)) }
    private val ula = checkNotNull(Cidr.parse("fc00::/7"))
    private val cgnat = checkNotNull(Cidr.parse("100.64.0.0/10"))

    fun evaluate(request: GateRequest, policy: LanPolicy): GateResult {
        val parsed = if (request.isUrl) parseUrl(request.raw) else parseHost(request.raw)
        when (parsed) {
            is HostKind.Block -> return done(parsed.code, false, emptyList(), null)
            is HostKind.Ip -> {
                val plain = unwrapMapped(parsed.address)
                val (allowed, code) = classify(plain, policy.vpnCidrs)
                val literal = formatLiteral(plain)
                val ips = if (allowed) listOf(literal) else emptyList()
                return done(code, false, ips, literal)
            }
            is HostKind.Name -> {
                if (!suffixMatches(parsed.name, policy.suffixes)) {
                    return done(LanReasonCode.BLOCKED_NAME_NOT_ALLOWLISTED, false, emptyList(), parsed.name)
                }
                if (request.resolveError || request.resolvedIps.isEmpty()) {
                    return done(LanReasonCode.BLOCKED_RESOLVE_FAILED, true, emptyList(), parsed.name)
                }
                val judged = request.resolvedIps.map { text -> text to classify(parseResolved(text), policy.vpnCidrs) }
                val allowed = judged.filter { it.second.first }.map { it.first }
                if (allowed.isEmpty()) {
                    return done(LanReasonCode.BLOCKED_RESOLVED_NOT_PRIVATE, true, emptyList(), parsed.name)
                }
                if (allowed.size < judged.size && request.mode == EvalMode.WEBVIEW_PREFLIGHT) {
                    return done(LanReasonCode.BLOCKED_MIXED_ANSWERS, true, emptyList(), parsed.name)
                }
                return done(LanReasonCode.ALLOWED_NAME_RESOLVED_PRIVATE, true, allowed, parsed.name)
            }
        }
    }

    private fun done(code: LanReasonCode, resolve: Boolean, ips: List<String>, host: String?): GateResult {
        val verdict = if (code.name.startsWith("ALLOWED")) LanVerdict.ALLOW else LanVerdict.BLOCK
        return GateResult(verdict, code, resolve, ips, host)
    }

    private sealed class HostKind {
        data class Ip(val address: InetAddress) : HostKind()
        data class Name(val name: String) : HostKind()
        data class Block(val code: LanReasonCode) : HostKind()
    }

    private fun parseUrl(raw: String): HostKind {
        val stripped = raw.trim { it.code <= 0x20 }
        if (stripped.any { it.code <= 0x20 || it.code == 0x7F }) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        if ('\\' in stripped) return HostKind.Block(LanReasonCode.BLOCKED_ENCODING)
        val match = Regex("^([A-Za-z][A-Za-z0-9+.-]*):(.*)$", RegexOption.DOT_MATCHES_ALL).matchEntire(stripped)
            ?: return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        val scheme = match.groupValues[1].lowercase()
        if (scheme !in schemes) return HostKind.Block(LanReasonCode.BLOCKED_SCHEME)
        val rest = match.groupValues[2]
        if (!rest.startsWith("//")) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        val auth = rest.drop(2).substringBeforeAny('/', '?', '#')
        if ('@' in auth) return HostKind.Block(LanReasonCode.BLOCKED_USERINFO)
        if (auth.isEmpty()) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        val host: String
        val port: String?
        if (auth.startsWith("[")) {
            if ("%25" in auth || '%' in auth.substringBefore(']')) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            val end = auth.indexOf(']')
            if (end < 0) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            host = auth.substring(1, end)
            val after = auth.substring(end + 1)
            port = when {
                after.startsWith(":") -> after.drop(1)
                after.isEmpty() -> null
                else -> "bad"
            }
            if (!portOk(port)) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            if (host.isEmpty()) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            return hostEval(host, bracketed = true, allowZone = false)
        }
        if ('%' in auth) return HostKind.Block(LanReasonCode.BLOCKED_ENCODING)
        if ('[' in auth || ']' in auth) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        if (auth.count { it == ':' } > 1) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        val colon = auth.indexOf(':')
        if (colon >= 0) {
            host = auth.substring(0, colon)
            port = auth.substring(colon + 1)
        } else {
            host = auth
            port = null
        }
        if (!portOk(port)) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        if (host.isEmpty()) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        return hostEval(host, bracketed = false, allowZone = false)
    }

    private fun parseHost(raw: String): HostKind {
        if (raw.isEmpty() || raw.any { it.code <= 0x20 || it.code == 0x7F }) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        if (raw.any { it == '\\' || it == '/' || it == '@' || it == '?' || it == '#' }) {
            return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        }
        if (raw.startsWith("[") && raw.endsWith("]")) return hostEval(raw.substring(1, raw.length - 1), bracketed = true, allowZone = false)
        if ('[' in raw || ']' in raw) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        return hostEval(raw, bracketed = false, allowZone = true)
    }

    private fun hostEval(original: String, bracketed: Boolean, allowZone: Boolean): HostKind {
        if (bracketed || ':' in original) {
            val address = parseIpv6(original, allowZone) ?: return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            return HostKind.Ip(address)
        }
        var host = original
        if ('%' in host) return HostKind.Block(LanReasonCode.BLOCKED_ENCODING)
        if (host.any { it.code > 0x7F }) {
            if (host.any { it in separators || isHidden(it) }) return HostKind.Block(LanReasonCode.BLOCKED_ENCODING)
            val encoded = try {
                IDN.toASCII(host.trimEnd('.'))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            }
            if (endsInNumber(encoded)) return HostKind.Block(LanReasonCode.BLOCKED_ENCODING)
            host = encoded + if (host.endsWith(".")) "." else ""
        }
        host = host.lowercase()
        if (host.endsWith(".")) {
            host = host.dropLast(1)
            if (host.isEmpty() || host.endsWith(".")) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            if (endsInNumber(host)) return HostKind.Block(LanReasonCode.BLOCKED_NONCANONICAL_IPV4)
        }
        if (endsInNumber(host)) {
            if (strict4.matches(host)) return HostKind.Ip(InetAddress.getByAddress(strictBytes(host)))
            val parts = host.split('.')
            if (parts.size == 4 && parts.all { it == "0" || it.matches(Regex("[1-9][0-9]*")) }) {
                return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            }
            return HostKind.Block(LanReasonCode.BLOCKED_NONCANONICAL_IPV4)
        }
        val labels = host.split('.')
        if (host.length > 253 || labels.any { it.isEmpty() || it.length > 63 || !labelRe.matches(it) }) {
            return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
        }
        for (label in labels) {
            if (label.startsWith("xn--")) {
                val decoded = try {
                    IDN.toUnicode(label)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
                }
                if (decoded == label) return HostKind.Block(LanReasonCode.BLOCKED_MALFORMED)
            }
        }
        return HostKind.Name(host)
    }

    private fun parseIpv6(text: String, allowZone: Boolean): InetAddress? {
        if ('%' in text && !allowZone) return null
        val bare = if (allowZone) text.substringBefore('%') else text
        if (bare.count { it == ':' } < 2) return null
        if (!bare.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) return null
        return try {
            val address = InetAddress.getByName(bare)
            when (address) {
                is Inet4Address -> if (':' in bare) address else null
                is Inet6Address -> address
                else -> null
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    private fun parseResolved(text: String): InetAddress {
        if (':' in text) return parseIpv6(text, allowZone = false) ?: InetAddress.getByName(text)
        return InetAddress.getByAddress(strictBytes(text))
    }

    private fun unwrapMapped(address: InetAddress): InetAddress {
        if (address !is Inet6Address) return address
        val bytes = address.address
        val mappedPrefix = byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xff.toByte(), 0xff.toByte())
        if (!bytes.copyOfRange(0, 12).contentEquals(mappedPrefix)) return address
        return InetAddress.getByAddress(bytes.copyOfRange(12, 16))
    }

    private fun formatLiteral(address: InetAddress): String {
        val bytes = address.address
        return if (bytes.size == 4) {
            bytes.joinToString(".") { (it.toInt() and 0xff).toString() }
        } else {
            compressIpv6(bytes)
        }
    }

    private fun classify(address: InetAddress, vpns: List<Cidr>): Pair<Boolean, LanReasonCode> {
        val plain = unwrapMapped(address)
        for (rule in deny) {
            if (rule.cidr.contains(plain)) return false to rule.code
        }
        val matchedVpn = vpns.any { it.contains(plain) }
        if (matchedVpn) {
            if (plain is Inet4Address && private4.any { it.contains(plain) }) return true to LanReasonCode.ALLOWED_PRIVATE_IPV4
            if (plain is Inet6Address && ula.contains(plain)) return true to LanReasonCode.ALLOWED_IPV6_ULA
            return true to LanReasonCode.ALLOWED_VPN_CIDR
        }
        if (plain is Inet4Address) {
            if (private4.any { it.contains(plain) }) return true to LanReasonCode.ALLOWED_PRIVATE_IPV4
            if (cgnat.contains(plain)) return false to LanReasonCode.BLOCKED_CGNAT_NO_VPN
            return false to LanReasonCode.BLOCKED_NOT_PRIVATE
        }
        if (ula.contains(plain)) return true to LanReasonCode.ALLOWED_IPV6_ULA
        return false to LanReasonCode.BLOCKED_NOT_PRIVATE
    }

    private fun suffixMatches(name: String, suffixes: Set<String>): Boolean {
        return suffixes.map { it.trim().trim('.').lowercase() }.filter { it.isNotEmpty() }.any { suffix ->
            name.endsWith(".$suffix")
        }
    }

    private fun endsInNumber(host: String): Boolean {
        val last = host.substringAfterLast('.')
        return last.matches(Regex("[0-9]+|0x[0-9a-f]*"))
    }

    private fun isHidden(ch: Char): Boolean {
        val type = Character.getType(ch)
        return type == Character.FORMAT.toInt() ||
            type == Character.SPACE_SEPARATOR.toInt() ||
            type == Character.CONTROL.toInt()
    }

    private fun portOk(port: String?): Boolean {
        if (port == null) return true
        if (!port.matches(Regex("[0-9]{1,5}"))) return false
        val value = port.toIntOrNull() ?: return false
        return value in 1..65535
    }

    private fun strictBytes(text: String): ByteArray = text.split('.').map { it.toInt().toByte() }.toByteArray()

    private fun String.substringBeforeAny(vararg chars: Char): String {
        val index = indexOfAny(chars)
        return if (index < 0) this else substring(0, index)
    }
}
