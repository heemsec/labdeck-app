package dev.heems.labdeck.net

enum class LanVerdict { ALLOW, BLOCK }

enum class LanReasonCode {
    ALLOWED_PRIVATE_IPV4,
    ALLOWED_IPV6_ULA,
    ALLOWED_VPN_CIDR,
    ALLOWED_NAME_RESOLVED_PRIVATE,
    BLOCKED_NOT_PRIVATE,
    BLOCKED_CGNAT_NO_VPN,
    BLOCKED_LOOPBACK,
    BLOCKED_LINK_LOCAL_V4,
    BLOCKED_LINK_LOCAL_V6,
    BLOCKED_UNSPECIFIED,
    BLOCKED_BROADCAST,
    BLOCKED_MULTICAST,
    BLOCKED_RESERVED,
    BLOCKED_TRANSITION_PREFIX,
    BLOCKED_NAME_NOT_ALLOWLISTED,
    BLOCKED_RESOLVED_NOT_PRIVATE,
    BLOCKED_MIXED_ANSWERS,
    BLOCKED_RESOLVE_FAILED,
    BLOCKED_MALFORMED,
    BLOCKED_NONCANONICAL_IPV4,
    BLOCKED_ENCODING,
    BLOCKED_USERINFO,
    BLOCKED_SCHEME,
}

enum class EvalMode { DNS, WEBVIEW_PREFLIGHT }

data class GateResult(
    val verdict: LanVerdict,
    val reasonCode: LanReasonCode,
    val resolveCalled: Boolean,
    val connectIps: List<String>,
    val canonicalHost: String?,
) {
    val allowed: Boolean get() = verdict == LanVerdict.ALLOW
}
