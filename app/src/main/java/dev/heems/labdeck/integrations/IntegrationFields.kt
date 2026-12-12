package dev.heems.labdeck.integrations

import android.content.Context
import androidx.core.content.edit

/** Non-secret integration fields. Tokens stay in [dev.heems.labdeck.security.SecretBox]. */
class IntegrationFields(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(key: String): String = prefs.getString(key, "").orEmpty()

    fun put(key: String, value: String) {
        prefs.edit().putString(key, value.trim()).commit()
    }

    fun flag(key: String): Boolean = prefs.getBoolean(key, false)

    fun putFlag(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).commit()
    }

    fun clear() {
        prefs.edit { clear() }
    }

    companion object {
        private const val PREFS = "labdeck_integration_fields"
        const val HA_URL = "ha_url"
        const val HA_MAC = "ha_mac"
        const val HA_IP = "ha_ip"
        const val HA_WATCH = "ha_watch"
        const val HA_TV = "ha_tv"
        const val HA_TV_KIND = "ha_tv_kind"
        const val HA_VACUUM = "ha_vacuum"
        const val HA_BUTTON = "ha_button"
        const val PVE_URL = "pve_url"
        const val PVE_POWER = "pve_power"
        const val NPM_URL = "npm_url"
        const val KUMA_URL = "kuma_url"
        const val KUMA_SLUG = "kuma_slug"
        const val GRAFANA = "grafana"
    }
}
