package dev.heems.labdeck.crash

import android.app.Application
import android.content.Context
import dev.heems.labdeck.BuildConfig
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.android.core.SentryAndroid
import io.sentry.protocol.App
import io.sentry.protocol.Device
import io.sentry.protocol.Mechanism
import io.sentry.protocol.OperatingSystem
import io.sentry.protocol.SdkVersion
import io.sentry.protocol.SentryException
import io.sentry.protocol.SentryStackFrame
import io.sentry.protocol.SentryStackTrace
import io.sentry.protocol.SentryThread
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.util.Date

/** Opt-in crash and ANR reports. A build with no valid DSN never starts the SDK. */
object CrashReporting {
    private val json = Json { ignoreUnknownKeys = true }

    val available: Boolean
        get() = CrashEgress.parseDsn(BuildConfig.SENTRY_DSN) != null

    fun start(app: Application) {
        val dsn = CrashEgress.parseDsn(BuildConfig.SENTRY_DSN) ?: return
        val consent = CrashConsent(app)
        if (!consent.enabled()) return
        val scrubber = CrashScrubber { consent.consentedAt() }
        SentryAndroid.init(app) { options ->
            options.dsn = dsn.raw
            options.release = "dev.heems.labdeck@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
            options.dist = BuildConfig.VERSION_CODE.toString()
            options.environment = if (BuildConfig.DEBUG) "debug" else "release"
            options.isDebug = false
            options.isEnableExternalConfiguration = false
            options.setServerName(null)
            options.isAttachServerName = false
            options.isSendDefaultPii = false
            options.isEnableNdk = false
            options.isEnableScopeSync = false
            options.isTombstoneEnabled = false
            options.isEnableAutoSessionTracking = false
            options.isSendClientReports = false
            options.isAttachThreads = false
            options.isAttachScreenshot = false
            options.isAttachViewHierarchy = false
            options.isEnableRootCheck = false
            options.isSendModules = false
            options.isCollectAdditionalContext = false
            options.isCollectExternalStorageContext = false
            options.isEnableScopePersistence = false
            options.isEnableSpotlight = false
            options.logs.isEnabled = false
            options.metrics.isEnabled = false
            options.tracesSampleRate = null
            options.profilesSampleRate = null
            options.isEnableUserInteractionTracing = false
            options.isEnableAutoActivityLifecycleTracing = false
            options.maxBreadcrumbs = 0
            runCatching {
                options.dataCollection.userInfo = false
            }
            options.isAnrEnabled = true
            options.isAttachAnrThreadDump = false
            options.isReportHistoricalAnrs = false
            options.maxCacheItems = 10
            options.beforeBreadcrumb = io.sentry.SentryOptions.BeforeBreadcrumbCallback { _, _ -> null }
            options.beforeSend = io.sentry.SentryOptions.BeforeSendCallback { event, _ -> scrubForSend(event, scrubber) }
        }
    }

    /** The event that would be sent, or null when the scrubber drops it. */
    fun scrubForSend(event: SentryEvent, scrubber: CrashScrubber): SentryEvent? {
        val scrubbed = scrubber.scrubJson(eventJson(event)) ?: return null
        return applyScrubbed(event, scrubbed)
    }

    fun disable(context: Context) {
        CrashConsent(context).set(false)
        runCatching { Sentry.close() }
        File(context.cacheDir, "sentry").deleteRecursively()
        File(context.filesDir, "INSTALLATION").delete()
    }

    fun erase(context: Context) {
        CrashConsent(context).clear()
        disable(context)
    }

    internal fun eventJson(event: SentryEvent): String = buildJsonObject {
        put("event_id", event.eventId?.toString().orEmpty())
        put("timestamp", JsonPrimitive((event.timestamp?.time ?: 0L) / 1000.0))
        put("level", event.level?.name?.lowercase() ?: "error")
        put("release", event.release ?: "unknown")
        event.dist?.let { put("dist", it) }
        put("environment", event.environment ?: "release")
        event.sdk?.let { sdk ->
            put("sdk", buildJsonObject {
                put("name", sdk.name)
                put("version", sdk.version)
            })
        }
        put("exception", buildJsonObject {
            put("values", buildJsonArray {
                event.exceptions.orEmpty().forEach { item ->
                    add(buildJsonObject {
                        put("type", item.type ?: "Throwable")
                        item.value?.let { put("value", it) }
                        item.module?.let { put("module", it) }
                        put("mechanism", buildJsonObject { put("type", item.mechanism?.type ?: "generic") })
                        item.stacktrace?.frames?.let { frames ->
                            put("stacktrace", buildJsonObject {
                                put("frames", buildJsonArray {
                                    frames.forEach { frame ->
                                        add(buildJsonObject {
                                            frame.module?.let { put("module", it) }
                                            frame.function?.let { put("function", it) }
                                            frame.filename?.let { put("filename", it) }
                                            frame.lineno?.let { put("lineno", it) }
                                        })
                                    }
                                })
                            })
                        }
                    })
                }
            })
        })
        put("contexts", buildJsonObject {
            event.contexts.app?.let { app ->
                put("app", buildJsonObject {
                    app.appVersion?.let { put("app_version", it) }
                    app.appBuild?.let { put("app_build", it) }
                })
            }
            event.contexts.operatingSystem?.let { os ->
                put("os", buildJsonObject {
                    os.version?.let { put("version", it) }
                })
            }
            event.contexts.device?.let { device ->
                put("device", buildJsonObject {
                    device.manufacturer?.let { put("manufacturer", it) }
                    device.model?.let { put("model", it) }
                })
            }
        })
        event.threads?.let { threads ->
            put("threads", buildJsonObject {
                put("values", buildJsonArray {
                    threads.forEach { thread ->
                        add(buildJsonObject {
                            thread.name?.let { put("name", it) }
                            thread.stacktrace?.frames?.let { frames ->
                                put("stacktrace", buildJsonObject {
                                    put("frames", buildJsonArray {
                                        frames.forEach { frame ->
                                            add(buildJsonObject {
                                                frame.module?.let { put("module", it) }
                                                frame.function?.let { put("function", it) }
                                                frame.filename?.let { put("filename", it) }
                                                frame.lineno?.let { put("lineno", it) }
                                            })
                                        }
                                    })
                                })
                            }
                        })
                    }
                })
            })
        }
    }.toString()

    private fun applyScrubbed(source: SentryEvent, scrubbed: String): SentryEvent {
        val obj = json.parseToJsonElement(scrubbed).jsonObject
        val event = SentryEvent()
        event.eventId = source.eventId
        event.timestamp = source.timestamp
        event.exceptions = obj["exception"]?.jsonObject?.get("values")?.jsonArray?.map { item ->
            val value = item.jsonObject
            SentryException().apply {
                type = value["type"]?.jsonPrimitive?.contentOrNull
                this.value = value["value"]?.jsonPrimitive?.contentOrNull
                module = value["module"]?.jsonPrimitive?.contentOrNull
                mechanism = Mechanism().apply { type = value["mechanism"]?.jsonObject?.get("type")?.jsonPrimitive?.contentOrNull }
                val frames = value["stacktrace"]?.jsonObject?.get("frames")?.jsonArray
                if (frames != null) {
                    stacktrace = SentryStackTrace(
                        frames.map { frame ->
                            val row = frame.jsonObject
                            SentryStackFrame().apply {
                                module = row["module"]?.jsonPrimitive?.contentOrNull
                                function = row["function"]?.jsonPrimitive?.contentOrNull
                                filename = row["filename"]?.jsonPrimitive?.contentOrNull
                                lineno = row["lineno"]?.jsonPrimitive?.intOrNull
                                isInApp = row["module"]?.jsonPrimitive?.contentOrNull?.startsWith("dev.heems.") == true
                            }
                        },
                    )
                }
            }
        }
        event.threads = obj["threads"]?.jsonObject?.get("values")?.jsonArray?.map { item ->
            val row = item.jsonObject
            SentryThread().apply {
                name = row["name"]?.jsonPrimitive?.contentOrNull
                id = row["id"]?.jsonPrimitive?.longOrNull
                isCrashed = row["crashed"]?.jsonPrimitive?.contentOrNull == "true"
                isCurrent = row["current"]?.jsonPrimitive?.contentOrNull == "true"
                isMain = row["main"]?.jsonPrimitive?.contentOrNull == "true"
                isDaemon = row["daemon"]?.jsonPrimitive?.contentOrNull == "true"
                state = row["state"]?.jsonPrimitive?.contentOrNull
                val frames = row["stacktrace"]?.jsonObject?.get("frames")?.jsonArray
                if (frames != null) {
                    stacktrace = SentryStackTrace(
                        frames.map { frame ->
                            val item = frame.jsonObject
                            SentryStackFrame().apply {
                                module = item["module"]?.jsonPrimitive?.contentOrNull
                                function = item["function"]?.jsonPrimitive?.contentOrNull
                                filename = item["filename"]?.jsonPrimitive?.contentOrNull
                                lineno = item["lineno"]?.jsonPrimitive?.intOrNull
                                isInApp = item["module"]?.jsonPrimitive?.contentOrNull?.startsWith("dev.heems.") == true
                            }
                        },
                    )
                }
            }
        } ?: emptyList()
        event.level = when (obj["level"]?.jsonPrimitive?.contentOrNull) {
            "fatal" -> SentryLevel.FATAL
            "warning" -> SentryLevel.WARNING
            else -> SentryLevel.ERROR
        }
        event.release = obj["release"]?.jsonPrimitive?.contentOrNull
        event.dist = obj["dist"]?.jsonPrimitive?.contentOrNull
        event.environment = obj["environment"]?.jsonPrimitive?.contentOrNull
        val contexts = obj["contexts"]?.jsonObject
        event.contexts.setApp(App().apply {
            appIdentifier = "dev.heems.labdeck"
            appVersion = contexts?.get("app")?.jsonObject?.get("app_version")?.jsonPrimitive?.contentOrNull
            appBuild = contexts?.get("app")?.jsonObject?.get("app_build")?.jsonPrimitive?.contentOrNull
        })
        event.contexts.setOperatingSystem(OperatingSystem().apply {
            name = "Android"
            version = contexts?.get("os")?.jsonObject?.get("version")?.jsonPrimitive?.contentOrNull
        })
        val device = contexts?.get("device")?.jsonObject
        event.contexts.setDevice(Device().apply {
            manufacturer = device?.get("manufacturer")?.jsonPrimitive?.contentOrNull
            model = device?.get("model")?.jsonPrimitive?.contentOrNull
        })
        obj["sdk"]?.jsonObject?.let { sdk ->
            event.sdk = SdkVersion(sdk["name"]?.jsonPrimitive?.content.orEmpty(), sdk["version"]?.jsonPrimitive?.content.orEmpty())
        }
        event.message = null
        event.setDebugMeta(null)
        event.setUnknown(null)
        event.contexts.keys().toList().filter { it != "app" && it != "os" && it != "device" }.forEach { event.contexts.remove(it) }
        return event
    }
}
