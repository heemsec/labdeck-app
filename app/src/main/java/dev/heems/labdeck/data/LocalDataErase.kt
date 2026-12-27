package dev.heems.labdeck.data

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.core.content.edit
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.webkit.WebViewFeature
import androidx.work.WorkManager
import dev.heems.labdeck.ui.browser.BrowserSessions
import dev.heems.labdeck.ui.certs.WebViewSsl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import java.util.concurrent.TimeUnit

fun erasePhraseMatches(typed: String): Boolean = typed.trim() == "ERASE"

fun profilesToDelete(names: List<String>): List<String> = names.filter { it.startsWith("svc-") }

class EraseHooks(
    val profileNames: () -> List<String> = { emptyList() },
    val deleteProfile: (String) -> Unit = {},
    val removeDynamicShortcuts: () -> Unit = {},
    val disablePinnedShortcuts: (List<String>) -> Unit = {},
    val pinnedIds: () -> List<String> = { emptyList() },
    val dropMemory: () -> Unit = {},
    val refreshWidget: () -> Unit = {},
    val clearSecrets: () -> Unit = {},
)

/**
 * Wipes local data, including each service WebView profile, shortcuts, and the widget.
 * Work is cancelled before the tables are cleared. The app never starts a foreground service.
 */
suspend fun eraseAllLocalData(
    context: Context,
    database: LabDeckDatabase,
    settings: SettingsStore,
    sessions: BrowserSessions? = null,
    hooks: EraseHooks = EraseHooks(),
) {
    val app = context.applicationContext
    val knownProfiles = profilesToDelete(hooks.profileNames())
    sessions?.destroyAll()
    dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.destroyAll()
    WebViewSsl.forget(sessions)
    runCatching {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }
    runCatching { WebStorage.getInstance().deleteAllData() }
    val failedNow = deleteUnloadedProfiles(knownProfiles)
    if (failedNow.isNotEmpty()) PendingProfileWipe.record(app, failedNow)
    hooks.profileNames().filter { it.startsWith("svc-") }.forEach { name ->
        runCatching { hooks.deleteProfile(name) }.onFailure { PendingProfileWipe.record(app, listOf(name)) }
    }
    dev.heems.labdeck.ui.shortcuts.PendingEntryStore.drop()
    val shortcutIds = withContext(Dispatchers.IO) {
        runCatching { database.services().list().map { "svc-${it.id}" } }.getOrElse { emptyList() }
    }
    val stillLoaded = deleteUnloadedProfiles(shortcutIds)
    if (stillLoaded.isNotEmpty()) PendingProfileWipe.record(app, stillLoaded)
    withContext(Dispatchers.IO) {
        runCatching {
            WorkManager.getInstance(app).cancelAllWork().result.get(5, TimeUnit.SECONDS)
        }
        database.clearAllTables()
        deleteTree(File(app.filesDir, "favicons"))
        deleteTree(File(app.filesDir, "service-icons"))
        app.cacheDir.listFiles()?.forEach { deleteTree(it) }
        deleteKeystoreAliases()
        dev.heems.labdeck.security.SecretBox(app).clear()
        dev.heems.labdeck.crash.CrashReporting.erase(app)
        dev.heems.labdeck.integrations.IntegrationFields(app).clear()
        hooks.clearSecrets()
        runCatching { app.getSystemService(NotificationManager::class.java)?.cancelAll() }
        runCatching { ShortcutManagerCompat.removeAllDynamicShortcuts(app) }
        hooks.removeDynamicShortcuts()
        val pinned = (shortcutIds + hooks.pinnedIds()).distinct()
        if (pinned.isNotEmpty()) {
            runCatching { ShortcutManagerCompat.disableShortcuts(app, pinned, "Removed") }
            hooks.disablePinnedShortcuts(pinned)
        }
        hooks.dropMemory()
        hooks.refreshWidget()
        dev.heems.labdeck.widget.WidgetPicks(app).clear()
        clearPrefsNow(app, "tools")
        clearPrefsNow(app, "crash_consent")
        dev.heems.labdeck.widget.setTileEnabled(app, dev.heems.labdeck.widget.WakeTileService::class.java, false)
        dev.heems.labdeck.widget.setTileEnabled(app, dev.heems.labdeck.widget.PauseTileService::class.java, false)
    }
    settings.clearAll()
}

fun androidProfileNames(): List<String> = runCatching {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return emptyList()
    labDeckProfiles().allProfileNames.toList()
}.getOrDefault(emptyList())

@SuppressLint("ApplySharedPref")
private fun clearPrefsNow(app: Context, name: String) {
    // commit() so a process death during erase cannot leave this file behind.
    app.getSharedPreferences(name, Context.MODE_PRIVATE).edit(commit = true) { clear() }
}

private fun deleteTree(file: File) {
    if (file.isDirectory) file.listFiles()?.forEach { deleteTree(it) }
    file.delete()
}

private fun deleteKeystoreAliases() {
    runCatching {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        keyStore.aliases().toList().forEach { alias -> keyStore.deleteEntry(alias) }
    }
}
