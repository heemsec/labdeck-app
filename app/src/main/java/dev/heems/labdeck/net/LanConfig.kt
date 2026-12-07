package dev.heems.labdeck.net

import java.net.IDN

enum class ConfigResult { VALID, INVALID, WARN_CONFIRM_REQUIRED, NORMALIZED }

data class IndexedWarning(val index: Int, val code: String)

data class ConfigCheck(
    val result: ConfigResult,
    val canonical: String? = null,
    val canonicalList: List<String>? = null,
    val reasonCode: String? = null,
    val warnings: List<String> = emptyList(),
    val indexedWarnings: List<IndexedWarning> = emptyList(),
    val index: Int? = null,
)

private val specialSingle = setOf(
    "lab", "internal", "local", "lan", "home", "localdomain", "corp", "intranet", "private", "test",
)
private val specialMulti = setOf("home.arpa")
private val wildcardDns = setOf("nip.io", "sslip.io", "xip.io", "traefik.me", "localtest.me", "lvh.me")
private val labelRe = Regex("^[a-z0-9_]([a-z0-9_-]*[a-z0-9_])?$")

private val denyRanges = listOf(
    "0.0.0.0/32" to "UNSPECIFIED",
    "::/128" to "UNSPECIFIED",
    "0.0.0.0/8" to "RESERVED",
    "127.0.0.0/8" to "LOOPBACK",
    "::1/128" to "LOOPBACK",
    "255.255.255.255/32" to "BROADCAST",
    "224.0.0.0/4" to "MULTICAST",
    "ff00::/8" to "MULTICAST",
    "169.254.0.0/16" to "LINK_LOCAL_V4",
    "fe80::/10" to "LINK_LOCAL_V6",
    "240.0.0.0/4" to "RESERVED",
    "fec0::/10" to "RESERVED",
    "64:ff9b::/96" to "TRANSITION_PREFIX",
    "64:ff9b:1::/48" to "TRANSITION_PREFIX",
    "2002::/16" to "TRANSITION_PREFIX",
    "2001::/32" to "TRANSITION_PREFIX",
    "::/96" to "TRANSITION_PREFIX",
).map { (text, code) -> checkNotNull(Cidr.parse(text)) to code }

private val private4 = listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16").map { checkNotNull(Cidr.parse(it)) }
private val ula = checkNotNull(Cidr.parse("fc00::/7"))
private val cgnat = checkNotNull(Cidr.parse("100.64.0.0/10"))

object LanConfig {
    const val MAX_VPN_CIDRS = 4

    fun suffix(raw: String): ConfigCheck {
        var text = raw.trim().lowercase()
        if (text.startsWith(".")) text = text.drop(1)
        if (text.endsWith(".")) text = text.dropLast(1)
        if (text.isEmpty()) return ConfigCheck(ConfigResult.INVALID, reasonCode = "EMPTY")
        text = try {
            IDN.toASCII(text)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return ConfigCheck(ConfigResult.INVALID, reasonCode = "MALFORMED")
        }
        if (endsInNumber(text) || ':' in text) return ConfigCheck(ConfigResult.INVALID, reasonCode = "IP_NOT_A_SUFFIX")
        if (text.split('.').any { it.isEmpty() || it.length > 63 || !labelRe.matches(it) }) {
            return ConfigCheck(ConfigResult.INVALID, reasonCode = "MALFORMED")
        }
        if (text == "arpa" || text.endsWith("in-addr.arpa") || text.endsWith("ip6.arpa")) {
            return ConfigCheck(ConfigResult.INVALID, reasonCode = "REVERSE_DNS_ZONE")
        }
        val labels = text.split('.')
        if (labels.size == 1 && text !in specialSingle) {
            return ConfigCheck(ConfigResult.INVALID, reasonCode = "PUBLIC_TLD")
        }
        val warnings = mutableListOf<String>()
        if (labels.size == 2 && text !in specialMulti) warnings += "BROAD_SUFFIX"
        if (text in wildcardDns || wildcardDns.any { text.endsWith(".$it") }) warnings += "WILDCARD_DNS_SERVICE"
        return ConfigCheck(ConfigResult.VALID, canonical = text, warnings = warnings)
    }

    fun vpnList(entries: List<String>, confirmed: Boolean = false): ConfigCheck {
        if (entries.size > MAX_VPN_CIDRS) return ConfigCheck(ConfigResult.INVALID, reasonCode = "TOO_MANY")
        val canonical = mutableListOf<String>()
        val warnings = mutableListOf<IndexedWarning>()
        val networks = mutableListOf<Cidr>()
        entries.forEachIndexed { index, raw ->
            val one = validateCidr(raw)
            if (one.result == ConfigResult.INVALID) {
                return ConfigCheck(ConfigResult.INVALID, reasonCode = one.reasonCode, index = index)
            }
            val net = checkNotNull(Cidr.parse(checkNotNull(one.canonical)))
            networks.forEach { other ->
                if (net.sameNetwork(other)) {
                    return ConfigCheck(ConfigResult.INVALID, reasonCode = "DUPLICATE_ENTRY", index = index)
                }
                if (net.overlaps(other)) {
                    return ConfigCheck(ConfigResult.INVALID, reasonCode = "OVERLAPPING_ENTRIES", index = index)
                }
            }
            networks += net
            canonical += checkNotNull(one.canonical)
            one.warnings.forEach { warnings += IndexedWarning(index, it) }
        }
        val public = warnings.any { it.code == "PUBLIC_RANGE" }
        val result = if (public && !confirmed) ConfigResult.WARN_CONFIRM_REQUIRED else ConfigResult.VALID
        return ConfigCheck(
            result = result,
            canonicalList = canonical,
            reasonCode = if (public && !confirmed) "PUBLIC_RANGE_UNCONFIRMED" else null,
            indexedWarnings = warnings,
        )
    }

    private fun validateCidr(raw: String): ConfigCheck {
        var text = raw.trim()
        val warnings = mutableListOf<String>()
        if ('/' !in text) {
            if (literalAddress(text) == null) return ConfigCheck(ConfigResult.INVALID, reasonCode = "MALFORMED")
            text += if (':' in text) "/128" else "/32"
            warnings += "NO_PREFIX_ASSUMED_HOST"
        }
        val parsed = Cidr.parse(text) ?: return ConfigCheck(ConfigResult.INVALID, reasonCode = "MALFORMED")
        val canonical = parsed.canonicalText()
        if (canonical != text && "NO_PREFIX_ASSUMED_HOST" !in warnings) warnings += "HOST_BITS_CLEARED"
        val minimum = if (parsed.network.address.size == 4) 8 else 16
        if (parsed.prefix < minimum) return ConfigCheck(ConfigResult.INVALID, reasonCode = "TOO_BROAD")
        for ((range, code) in denyRanges) {
            if (parsed.overlaps(range)) return ConfigCheck(ConfigResult.INVALID, reasonCode = "OVERLAPS_$code")
        }
        val insidePrivate = if (parsed.network.address.size == 4) {
            private4.any { parsed.isSubnetOf(it) }
        } else {
            parsed.isSubnetOf(ula)
        }
        if (insidePrivate) {
            warnings += "REDUNDANT_ALREADY_PRIVATE"
        } else if (!(parsed.network.address.size == 4 && parsed.isSubnetOf(cgnat))) {
            warnings += "PUBLIC_RANGE"
        }
        return ConfigCheck(ConfigResult.VALID, canonical = canonical, warnings = warnings)
    }

    private fun endsInNumber(host: String): Boolean {
        val last = host.substringAfterLast('.')
        return last.matches(Regex("[0-9]+|0x[0-9a-f]*"))
    }
}

data class EditorUrl(
    val result: ConfigResult,
    val normalized: String? = null,
    val reasonCode: String? = null,
)

fun normalizeServiceUrl(raw: String): EditorUrl {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return EditorUrl(ConfigResult.INVALID, reasonCode = "EMPTY")
    editorIpv6(trimmed)?.let { literal ->
        return EditorUrl(ConfigResult.NORMALIZED, normalized = "https://[$literal]/")
    }
    var text = trimmed
    if (text.startsWith("//")) {
        text = "https:$text"
    } else if (!Regex("^[A-Za-z][A-Za-z0-9+.-]*:(?![0-9])").containsMatchIn(text)) {
        text = "https://$text"
    }
    val match = Regex("^([A-Za-z][A-Za-z0-9+.-]*):(.*)$", RegexOption.DOT_MATCHES_ALL).matchEntire(text)
        ?: return EditorUrl(ConfigResult.NORMALIZED, normalized = text)
    val scheme = match.groupValues[1].lowercase()
    val rest = match.groupValues[2]
    if (!rest.startsWith("//")) return EditorUrl(ConfigResult.NORMALIZED, normalized = "$scheme:$rest")
    val body = rest.drop(2)
    val cut = body.indexOfAny(charArrayOf('/', '?', '#'))
    var auth = if (cut < 0) body else body.substring(0, cut)
    var tail = if (cut < 0) "" else body.substring(cut)
    if ('@' !in auth) auth = auth.lowercase()
    if (!tail.startsWith("/")) tail = "/$tail"
    return EditorUrl(ConfigResult.NORMALIZED, normalized = "$scheme://$auth$tail")
}

private fun editorIpv6(text: String): String? {
    val bare = text.substringBefore('%')
    if (bare.count { it == ':' } < 2 || bare.startsWith("[")) return null
    if (!bare.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) return null
    return try {
        java.net.InetAddress.getByName(bare)
        bare.lowercase()
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}
