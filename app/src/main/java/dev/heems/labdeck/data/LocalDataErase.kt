package dev.heems.labdeck.data

import android.app.NotificationManager
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.annotation.MainThread
import androidx.webkit.ProfileStore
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
    clearWebViewData(hooks, sessions)
    WebViewSsl.clearProfiles(app, profilesToDelete(hooks.profileNames()))
    sessions?.destroyAll()
    dev.heems.labdeck.ui.shortcuts.PendingEntryStore.drop()
    withContext(Dispatchers.IO) {
        runCatching {
            WorkManager.getInstance(app).cancelAllWork().result.get(5, TimeUnit.SECONDS)
        }
        val shortcutIds = runCatching { database.services().list().map { "svc-${it.id}" } }.getOrDefault(emptyList())
        database.clearAllTables()
        deleteTree(File(app.filesDir, "favicons"))
        deleteTree(File(app.filesDir, "service-icons"))
        app.cacheDir.listFiles()?.forEach { deleteTree(it) }
        deleteKeystoreAliases()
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
        WidgetPicksClear(app)
    }
    settings.clearAll()
}

private fun WidgetPicksClear(context: Context) {
    runCatching { dev.heems.labdeck.widget.WidgetPicks(context).clear() }
}

@MainThread
private fun clearWebViewData(hooks: EraseHooks, sessions: BrowserSessions?) {
    WebViewSsl.forget(sessions)
    profilesToDelete(hooks.profileNames()).forEach { name -> runCatching { hooks.deleteProfile(name) } }
    runCatching {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }
    runCatching { WebStorage.getInstance().deleteAllData() }
}

fun androidProfileNames(): List<String> = runCatching {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return emptyList()
    ProfileStore.getInstance().allProfileNames.toList()
}.getOrDefault(emptyList())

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
