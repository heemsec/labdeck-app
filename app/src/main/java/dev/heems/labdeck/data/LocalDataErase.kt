package dev.heems.labdeck.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.annotation.MainThread
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.heems.labdeck.ui.certs.WebViewSsl
import java.io.File
import java.security.KeyStore

fun erasePhraseMatches(typed: String): Boolean = typed.trim() == "ERASE"

/**
 * Wipes everything LabDeck stored on the device and leaves onboarding to run again.
 * WorkManager jobs are cancelled. The app never starts a foreground service.
 */
suspend fun eraseAllLocalData(context: Context, database: LabDeckDatabase, settings: SettingsStore) {
    val app = context.applicationContext
    clearWebViewData()
    withContext(Dispatchers.IO) {
        runCatching { WorkManager.getInstance(app).cancelAllWork() }
        database.clearAllTables()
        deleteTree(File(app.filesDir, "favicons"))
        deleteTree(File(app.filesDir, "service-icons"))
        deleteKeyMaterial(app.filesDir)
        deleteKeyMaterial(app.noBackupFilesDir)
        app.cacheDir.listFiles()?.forEach { deleteTree(it) }
        deleteKeystoreAliases()
    }
    settings.clearAll()
}

@MainThread
private fun clearWebViewData() {
    WebViewSsl.forget()
    runCatching {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }
    runCatching { WebStorage.getInstance().deleteAllData() }
}

private fun deleteTree(file: File) {
    if (file.isDirectory) file.listFiles()?.forEach { deleteTree(it) }
    file.delete()
}

private fun deleteKeyMaterial(dir: File) {
    dir.listFiles()?.forEach { file ->
        val name = file.name.lowercase()
        if (name.contains("tink") || name.endsWith(".keyset") || name.contains("keyset")) deleteTree(file)
    }
}

private fun deleteKeystoreAliases() {
    runCatching {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        keyStore.aliases().toList().forEach { alias -> keyStore.deleteEntry(alias) }
    }
}
