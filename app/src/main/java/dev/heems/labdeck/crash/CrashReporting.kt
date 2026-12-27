package dev.heems.labdeck.crash

import android.app.Application
import android.content.Context
import dev.heems.labdeck.BuildConfig
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.android.core.SentryAndroid
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/** Opt-in crash and ANR reports. A build with no valid DSN never starts the SDK. */
object CrashReporting {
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
            options.isEnableExternalConfiguration = false
            options.isSendDefaultPii = false
            options.isAnrEnabled = true
            options.isAttachAnrThreadDump = false
            options.isEnableAutoSessionTracking = false
            options.maxBreadcrumbs = 0
            options.beforeBreadcrumb = io.sentry.SentryOptions.BeforeBreadcrumbCallback { _, _ -> null }
            options.beforeSend = io.sentry.SentryOptions.BeforeSendCallback { event, _ ->
                if (scrubber.scrubJson(minimalJson(event)) == null) null else strip(event, scrubber)
            }
        }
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

    private fun strip(event: SentryEvent, scrubber: CrashScrubber): SentryEvent {
        event.request = null
        event.user = null
        event.breadcrumbs = null
        event.exceptions?.forEach { item -> item.value = scrubber.cleanMessage(item.value) }
        return event
    }

    private fun minimalJson(event: SentryEvent): String {
        val exception = event.exceptions?.firstOrNull()
        return buildJsonObject {
            put("event_id", event.eventId?.toString().orEmpty())
            put("timestamp", JsonPrimitive((event.timestamp?.time ?: 0L) / 1000.0))
            put("level", event.level?.name?.lowercase() ?: "error")
            put("release", event.release ?: "unknown")
            event.dist?.let { put("dist", it) }
            put("environment", event.environment ?: "release")
            put(
                "exception",
                buildJsonObject {
                    put(
                        "values",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("type", exception?.type ?: "Throwable")
                                    exception?.value?.let { put("value", it) }
                                    put("mechanism", buildJsonObject { put("type", "generic") })
                                },
                            )
                        },
                    )
                },
            )
        }.toString()
    }
}
