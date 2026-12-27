package dev.heems.labdeck.crash

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Rebuilds a crash event from an allow-list. A consent time of 0 skips the time gate so the
 * published vectors can check the field rules on their own.
 */
class CrashScrubber(private val consentAtMillis: () -> Long) {
    private val json = Json { ignoreUnknownKeys = true }

    fun scrubJson(eventJson: String): String? {
        val event = json.parseToJsonElement(eventJson).jsonObject
        val consent = consentAtMillis()
        val timestampMs = ((event["timestamp"]?.jsonPrimitive?.doubleOrNull ?: 0.0) * 1000).toLong()
        if (consent > 0 && timestampMs < consent) return null
        val exceptions = event["exception"]?.jsonObject?.get("values")?.jsonArray.orEmpty()
        if (exceptions.isEmpty()) return null
        val cleaned = exceptions.take(10).map { cleanException(it.jsonObject) }
        val threads = event["threads"]?.jsonObject?.get("values")?.jsonArray.orEmpty().take(8).mapIndexed { index, thread ->
            cleanThread(thread.jsonObject, index + 1)
        }
        val built = buildJsonObject {
            put("event_id", event["event_id"]?.jsonPrimitive?.contentOrNull ?: "")
            put("timestamp", event["timestamp"] ?: JsonPrimitive(0))
            put("platform", "java")
            put("level", level(event["level"]?.jsonPrimitive?.contentOrNull))
            put("release", event["release"]?.jsonPrimitive?.contentOrNull?.takeIf { RELEASE.matches(it) } ?: "unknown")
            event["dist"]?.jsonPrimitive?.contentOrNull?.takeIf { DIGITS.matches(it) }?.let { put("dist", it) }
            put("environment", event["environment"]?.jsonPrimitive?.contentOrNull?.takeIf { it == "release" || it == "debug" } ?: "release")
            sdk(event["sdk"]?.jsonObject)?.let { put("sdk", it) }
            put("exception", buildJsonObject { put("values", JsonArray(cleaned)) })
            if (threads.isNotEmpty()) put("threads", buildJsonObject { put("values", JsonArray(threads)) })
            put("contexts", contexts(event["contexts"]?.jsonObject))
        }
        return if (tripwire(built)) null else built.toString()
    }

    fun cleanMessage(value: String?): String? {
        if (value.isNullOrEmpty()) return null
        return if (leaky(value, null)) REDACTED else value.take(200)
    }

    private fun cleanException(value: JsonObject): JsonObject = buildJsonObject {
        put("type", ident(value["type"]?.jsonPrimitive?.contentOrNull, 120) ?: "Throwable")
        cleanMessage(value["value"]?.jsonPrimitive?.contentOrNull)?.let { put("value", it) }
        ident(value["module"]?.jsonPrimitive?.contentOrNull, 200)?.let { put("module", it) }
        value["thread_id"]?.let { put("thread_id", it) }
        val mechanism = value["mechanism"]?.jsonObject
        put("mechanism", buildJsonObject {
            put("type", mechanism?.get("type")?.jsonPrimitive?.contentOrNull?.takeIf { MECH.matches(it) } ?: "generic")
            mechanism?.get("handled")?.jsonPrimitive?.booleanOrNull?.let { put("handled", it) }
            mechanism?.get("synthetic")?.jsonPrimitive?.booleanOrNull?.let { put("synthetic", it) }
        })
        cleanStack(value["stacktrace"]?.jsonObject)?.let { put("stacktrace", it) }
    }

    private fun cleanThread(value: JsonObject, index: Int): JsonObject = buildJsonObject {
        value["id"]?.let { put("id", it) }
        val name = value["name"]?.jsonPrimitive?.contentOrNull
        put("name", name?.takeIf { THREAD_OK.matches(it) && !leaky(it, TRIPWIRE) } ?: "thread-$index")
        listOf("crashed", "current", "main", "daemon").forEach { key ->
            value[key]?.jsonPrimitive?.booleanOrNull?.let { put(key, it) }
        }
        value["priority"]?.let { put("priority", it) }
        value["state"]?.jsonPrimitive?.contentOrNull?.takeIf { it in THREAD_STATES }?.let { put("state", it) }
        cleanStack(value["stacktrace"]?.jsonObject)?.let { put("stacktrace", it) }
    }

    private fun cleanStack(stack: JsonObject?): JsonObject? {
        val frames = stack?.get("frames")?.jsonArray.orEmpty().mapNotNull { cleanFrame(it.jsonObject) }.take(60)
        if (frames.isEmpty()) return null
        return buildJsonObject { put("frames", JsonArray(frames)) }
    }

    private fun cleanFrame(frame: JsonObject): JsonObject? {
        val module = frame["module"]?.jsonPrimitive?.contentOrNull ?: return null
        if (FRAME_PREFIXES.none { module.startsWith(it) } || ident(module, 200) == null) return null
        return buildJsonObject {
            put("module", module)
            put("function", frame["function"]?.jsonPrimitive?.contentOrNull?.takeIf { FUNCTION.matches(it) } ?: "?")
            frame["filename"]?.jsonPrimitive?.contentOrNull?.substringAfterLast('/')?.takeIf { FILENAME.matches(it) }?.let { put("filename", it) }
            frame["lineno"]?.jsonPrimitive?.intOrNull?.takeIf { it in 1..999_999 }?.let { put("lineno", it) }
            put("in_app", module.startsWith("dev.heems."))
        }
    }

    private fun contexts(source: JsonObject?): JsonObject = buildJsonObject {
        val app = source?.get("app")?.jsonObject
        put("app", buildJsonObject {
            put("app_identifier", "dev.heems.labdeck")
            app?.get("app_version")?.jsonPrimitive?.contentOrNull?.takeIf { APP_VER.matches(it) }?.let { put("app_version", it) }
            app?.get("app_build")?.jsonPrimitive?.contentOrNull?.takeIf { DIGITS.matches(it) }?.let { put("app_build", it) }
            app?.get("in_foreground")?.jsonPrimitive?.booleanOrNull?.let { put("in_foreground", it) }
        })
        val os = source?.get("os")?.jsonObject
        put("os", buildJsonObject {
            put("name", "Android")
            os?.get("version")?.jsonPrimitive?.contentOrNull?.takeIf { OS_VER.matches(it) }?.let { put("version", it) }
        })
        val device = source?.get("device")?.jsonObject
        val manufacturer = device?.get("manufacturer")?.jsonPrimitive?.contentOrNull?.takeIf { plainModel(it) }
        val model = device?.get("model")?.jsonPrimitive?.contentOrNull?.takeIf { plainModel(it) }
        if (manufacturer != null || model != null) {
            put("device", buildJsonObject {
                manufacturer?.let { put("manufacturer", it) }
                model?.let { put("model", it) }
            })
        }
    }

    private fun sdk(value: JsonObject?): JsonObject? {
        val name = value?.get("name")?.jsonPrimitive?.contentOrNull?.takeIf { SDK_NAME.matches(it) } ?: return null
        val version = value["version"]?.jsonPrimitive?.contentOrNull?.takeIf { SDK_VER.matches(it) } ?: return null
        return buildJsonObject {
            put("name", name)
            put("version", version)
        }
    }

    private fun level(value: String?) = when (value) {
        "fatal", "error", "warning" -> value
        else -> "error"
    }

    private fun leaky(text: String, only: Set<String>?): Boolean {
        val probe = SAFE_CLASS.replace(text, "CLS")
        return DETECTORS.any { (name, regex) -> (only == null || name in only) && regex.containsMatchIn(probe) }
    }

    private fun tripwire(event: JsonObject): Boolean {
        val strings = mutableListOf<String>()
        event["exception"]?.jsonObject?.get("values")?.jsonArray?.forEach { item ->
            item.jsonObject["type"]?.jsonPrimitive?.contentOrNull?.let { strings += it }
            val message = item.jsonObject["value"]?.jsonPrimitive?.contentOrNull
            if (message != null && message != REDACTED) strings += message
        }
        event["threads"]?.jsonObject?.get("values")?.jsonArray?.forEach { item ->
            item.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.let { strings += it }
        }
        event["contexts"]?.jsonObject?.get("device")?.jsonObject?.let { device ->
            device["manufacturer"]?.jsonPrimitive?.contentOrNull?.let { strings += it }
            device["model"]?.jsonPrimitive?.contentOrNull?.let { strings += it }
        }
        return strings.any { leaky(it, TRIPWIRE) }
    }

    private fun plainModel(value: String) = PLAIN_MODEL.matches(value) && !leaky(value, null)
    private fun ident(value: String?, max: Int) = value?.takeIf { it.length <= max && IDENT.matches(it) }

    companion object {
        const val REDACTED = "[redacted]"
        private val FRAME_PREFIXES = listOf(
            "dev.heems.", "android.", "androidx.", "kotlin.", "kotlinx.", "java.", "javax.",
            "okhttp3.", "okio.", "libcore.", "dalvik.", "com.android.", "com.google.crypto.tink.",
            "org.bouncycastle.", "org.json.",
        )
        private val SAFE_CLASS = Regex("""\b(?:java|javax|android|androidx|kotlin|kotlinx|dev\.heems|okhttp3|okio|libcore|dalvik|com\.android|org\.json|com\.google\.crypto\.tink|org\.bouncycastle)(?:\.[A-Za-z_$][\w$]*)+""")
        private val IDENT = Regex("""[A-Za-z_$][\w$]*(?:\.[A-Za-z_$][\w$]*)*""")
        private val RELEASE = Regex("""dev\.heems\.labdeck@[0-9A-Za-z.\-+]{1,40}""")
        private val DIGITS = Regex("""[0-9]{1,9}""")
        private val APP_VER = Regex("""[0-9A-Za-z.\-+]{1,32}""")
        private val OS_VER = Regex("""[0-9]{1,2}(?:\.[0-9]{1,2}){0,2}""")
        private val SDK_NAME = Regex("""[a-z.\-_]{1,40}""")
        private val SDK_VER = Regex("""[0-9A-Za-z.\-+]{1,24}""")
        private val MECH = Regex("""[A-Za-z0-9_\-]{1,40}""")
        private val FUNCTION = Regex("""[\w$<>\-\[\] ]{1,100}""")
        private val FILENAME = Regex("""[\w.\-]{1,80}\.(?:kt|java)""")
        private val PLAIN_MODEL = Regex("""[A-Za-z0-9 _\-.+()]{1,40}""")
        private val THREAD_OK = Regex("""main|RenderThread|Thread-\d{1,4}|pool-\d{1,3}-thread-\d{1,3}|DefaultDispatcher-worker-\d{1,3}|OkHttp Dispatcher|OkHttp TaskRunner|arch_disk_io_\d|queued-work-looper|WM[\w\-]{0,30}""")
        private val TRIPWIRE = setOf("url", "ipv4", "ipv6", "fingerprint", "email", "long-hex", "jwt", "cert-subject", "non-ascii-or-control", "secret-word")
        private val THREAD_STATES = setOf(
            "RUNNABLE", "BLOCKED", "WAITING", "TIMED_WAITING", "NEW", "TERMINATED",
            "Native", "Runnable", "Blocked", "Waiting", "TimedWaiting", "Sleeping",
        )
        private val DETECTORS = listOf(
            "url" to Regex("""[a-z][a-z0-9+.-]*://|www\.""", RegexOption.IGNORE_CASE),
            "ipv4" to Regex("""\b\d{1,3}(?:\.\d{1,3}){3}\b"""),
            "ipv6" to Regex("""\[[0-9a-f:]+\]|(?:[0-9a-f]{0,4}:){2,}[0-9a-f]{0,4}""", RegexOption.IGNORE_CASE),
            "fingerprint" to Regex("""(?:[0-9A-Fa-f]{2}:){7,}[0-9A-Fa-f]{2}"""),
            "hostport" to Regex("""\b[A-Za-z][\w-]*:\d{2,5}\b"""),
            "email" to Regex("""\b[^@\s]+@[^@\s]+\.[^@\s]+"""),
            "dotted-name" to Regex("""\b[\w-]+\.[\w.-]+\b"""),
            "quoted" to Regex("""["'][^"']+["']"""),
            "long-hex" to Regex("""\b[0-9a-fA-F]{16,}\b"""),
            "long-token" to Regex("""\b[A-Za-z0-9_\-]{24,}\b"""),
            "jwt" to Regex("""eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+"""),
            "secret-word" to Regex("""bearer|basic|token|apikey|secret|password|authorization|cookie""", RegexOption.IGNORE_CASE),
            "cert-subject" to Regex("""\b(?:CN|O|OU|C|L|ST|DC)=|-----BEGIN"""),
            "path" to Regex("""(?:^|[\s"'])/(?:[\w.-]+/)+"""),
            "non-ascii-or-control" to Regex("""[^\x20-\x7E]"""),
        )
    }
}
