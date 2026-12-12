# LabDeck Phase 6 integration fixtures

HTTP request/response cases for Home Assistant (Wake PC), AdGuard Home, Proxmox VE, Nginx Proxy Manager and Uptime Kuma, plus cross-cutting security cases and raw Wake-on-LAN packet vectors. Placeholders only: `192.168.50.x`, `10.0.0.x`, RFC 5737 ranges (`192.0.2.0/24`, `198.51.100.0/24`, `203.0.113.0/24`), `*.example.lab` / `*.example.lan` names, RFC 7042 documentation MACs and `${NAME}` secret placeholders.

Full explanation, sources and spec gaps: `../phase6-fixtures-notes.md`.

## Layout

```
index.json                    every case: id, file, integration, category, outcome, error category
home-assistant/               HA endpoint cases (+ home-assistant/scenarios/: multi-step Wake PC flows)
adguard/  proxmox/  nginx-proxy-manager/  uptime-kuma/
security/                     LanGate, cleartext opt-in, TLS, redirects after auth, scrubbing, origin binding, UDP WoL targets
wol/magic_packet_vectors.json MAC -> 102-byte packet, invalid MACs, parser quirks, UDP targets
upstream-refs/                copies of the upstream source files the cases were checked against
tools/generate.py             regenerates everything (nice python3 tools/generate.py)
tools/verify_fixtures.py      checks JSON, generated-body sizes, WoL packets, placeholder hygiene
```

## Case file format

One JSON file per case:

```json
{
  "name": "ha.wake.modeA.broadcast.success",
  "integration": "home-assistant",
  "category": "success",
  "description": "...",
  "preconditions": { "cleartext_allowlist": [], "dns": {}, "power_enabled": true },
  "request":  { "method": "POST", "base": {"scheme":"https","host":"192.168.50.10","port":8123}, "path": "/api/...", "headers": {"Authorization": "Bearer ${HA_TOKEN}"}, "body": {"json": {}} },
  "response": { "status": 200, "headers": {"Content-Type": "application/json"}, "body_json": [] },
  "expect":   { "outcome": "Ok", "fields": {}, "requests_sent": 1, "basis": "upstream" },
  "secret_names": ["HA_TOKEN"],
  "sources": ["https://..."]
}
```

- The response body is in exactly one of `body_json` (JSON value), `body_text` (raw text) or `body_generated` (built at test time, for oversize cases); none means an empty body.
- `response.behavior` describes transport failures: `no_response`, `stall_body` (`delay_ms`), `disconnect_mid_body`, `disconnect_at_start`, `connect_refused`.
- `response.chunked: true` means send the body with chunked transfer encoding and no Content-Length.
- Multi-step flows use `steps: [{t_ms, request, response}]` (virtual time) instead of `request`/`response`.
- `${NAME}` placeholders are replaced from `index.json` → `secrets`. They are fake values such as `TEST-TOKEN-NOT-REAL`.

## expect

`outcome` is one of `Ok`, `Error`, `Proceed` (gate/opt-in let the request go), `TwoFactorRequired` (NPM), `NotUsed` (out of scope). Errors carry `error.category`:

| Category | Meaning | PR #13 `CallFailure` today |
|---|---|---|
| `Auth` | 401/403, and NPM 400 for bad login or expired JWT | `UNAUTHORIZED` (NPM 400 becomes `HTTP`) |
| `Network` | timeout, disconnect, connection refused | `TIMEOUT` / `HTTP` |
| `Parse` | truncated, wrong types, HTML page, empty body where JSON is required | `MALFORMED` |
| `Tls` | unpinned, pin mismatch, untrusted chain | `HTTP` |
| `NotOnLan` | LanGate blocked | `BLOCKED` |
| `CleartextRefused` | plain http origin not opted in | `CLEARTEXT` |
| `Redirect` | 3xx that must not be followed | `HTTP` |
| `TooLarge` | body over the cap | none |
| `Http` | other 4xx/5xx, Proxmox 595/596 | `HTTP` |
| `PermissionNeeded` | Android 17 local-network permission denied | none |
| `Validation` | bad MAC, bad domain, secret with control characters (before sending) | none |
| `PowerTokenRequired`, `ConfirmRequired` | Proxmox power gates | `UNAUTHORIZED` / `HTTP` |

`basis` says where the expectation comes from: `upstream` (documented or in upstream source), `recommended` (my suggestion where upstream is silent), or a repo/spec reference.

## Loading into a Kotlin MockWebServer test

Copy this folder to `app/src/test/resources/phase6-fixtures/` in a branch (helper does not write to the repo). Sketch:

```kotlin
@Serializable data class Base(val scheme: String, val host: String, val port: Int)
@Serializable data class Req(val method: String, val base: Base, val path: String,
    val headers: Map<String, String> = emptyMap(), val query: Map<String, String> = emptyMap(), val body: JsonObject? = null)
@Serializable data class Resp(val status: Int = 200, val headers: Map<String, String> = emptyMap(),
    val body_json: JsonElement? = null, val body_text: String? = null, val body_generated: Gen? = null,
    val chunked: Boolean = false, val behavior: Behavior? = null)
@Serializable data class Gen(val kind: String, val size_expr: String, val unit: String? = null,
    val prefix: String? = null, val suffix: String? = null, val filler: String? = null)
@Serializable data class Behavior(val type: String, val delay_ms: Long = 0)
@Serializable data class Err(val category: String, val detail: String? = null)
@Serializable data class Expect(val outcome: String, val error: Err? = null, val fields: JsonObject? = null,
    val requests_sent: Int? = null, val followup_requests: Int? = null, val auth_header_resent: Boolean? = null)
@Serializable data class Case(val name: String, val integration: String, val category: String,
    val request: Req? = null, val response: Resp? = null, val expect: Expect, val secret_names: List<String> = emptyList())

val json = Json { ignoreUnknownKeys = true }
fun loadCase(path: String): Case =
    json.decodeFromString(javaClass.classLoader!!.getResource("phase6-fixtures/$path")!!.readText())

fun Resp.toMockResponse(cap: Int): MockResponse {
    val r = MockResponse().setResponseCode(status)
    headers.forEach { (k, v) -> r.addHeader(k, v) }
    val bytes: ByteArray? = when {
        body_json != null -> body_json.toString().encodeToByteArray()
        body_text != null -> body_text.encodeToByteArray()
        body_generated != null -> materialize(body_generated, cap)
        else -> null
    }
    if (bytes != null) {
        if (chunked) r.setChunkedBody(okio.Buffer().write(bytes), 8192) else r.setBody(okio.Buffer().write(bytes))
    }
    when (behavior?.type) {
        "no_response" -> r.setSocketPolicy(SocketPolicy.NO_RESPONSE)
        "disconnect_at_start" -> r.setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)
        "disconnect_mid_body" -> r.setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        "stall_body" -> { r.throttleBody(1, behavior.delay_ms, TimeUnit.MILLISECONDS) }
        "connect_refused" -> { /* do not start a server on that port, or shut it down first */ }
    }
    return r
}
```

Notes:
- MockWebServer binds to loopback, which LanGate blocks. Test `GatedWire` with a `LanGate` whose resolver maps the fixture host to a private address, or point the LanGate check at the fixture URL and rewrite only the socket target. Do not loosen LanGate for tests.
- Replace `${NAME}` in headers and bodies from `index.json.secrets` before enqueueing, and assert afterwards that none of those values appear in captured logs.
- Redirect and gate cases assert `requests_sent` / `followup_requests`: count `server.requestCount` and check that no second server received an `Authorization` header.
