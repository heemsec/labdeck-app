package dev.heems.labdeck.security

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.KeyTemplates
import java.security.KeyStore

/**
 * AdGuard credentials live in a Tink keyset. The master key is in Android Keystore.
 * The in-memory primitive is dropped on erase. Values are never written to logs.
 */
class SecretBox(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Volatile
    private var aead: Aead? = null

    fun put(name: String, value: String) {
        val encrypted = cipher().encrypt(value.encodeToByteArray(), name.encodeToByteArray())
        prefs.edit().putString(name, android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP)).commit()
    }

    fun get(name: String): String? {
        val stored = prefs.getString(name, null) ?: return null
        return runCatching {
            val bytes = android.util.Base64.decode(stored, android.util.Base64.NO_WRAP)
            cipher().decrypt(bytes, name.encodeToByteArray()).decodeToString()
        }.getOrNull()
    }

    fun has(name: String): Boolean = prefs.contains(name)

    fun remove(name: String) {
        prefs.edit().remove(name).commit()
    }

    fun clear() {
        aead = null
        prefs.edit().clear().commit()
        app.getSharedPreferences(KEYSET_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        runCatching {
            val store = KeyStore.getInstance("AndroidKeyStore")
            store.load(null)
            if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
        }
    }

    private fun cipher(): Aead {
        aead?.let { return it }
        synchronized(this) {
            aead?.let { return it }
            AeadConfig.register()
            val handle = AndroidKeysetManager.Builder()
                .withSharedPref(app, KEYSET_NAME, KEYSET_PREFS)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri("android-keystore://$ALIAS")
                .build()
                .keysetHandle
            return handle.getPrimitive(Aead::class.java).also { aead = it }
        }
    }

    companion object {
        const val ADGUARD = "adguard-credentials"
        const val HOME_ASSISTANT = "home-assistant-token"
        const val PROXMOX = "proxmox-token"
        const val PROXMOX_POWER = "proxmox-power-token"
        const val NPM = "npm-login"
        private const val PREFS = "labdeck_secret_values"
        private const val KEYSET_PREFS = "labdeck_secrets"
        private const val KEYSET_NAME = "labdeck_keyset"
        private const val ALIAS = "labdeck_master_key"
    }
}
