package dev.heems.labdeck.data

import android.content.Context
import android.content.res.Configuration
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.heems.labdeck.checks.parseQuietClock
import androidx.datastore.preferences.preferencesDataStore
import dev.heems.labdeck.net.Cidr
import dev.heems.labdeck.net.ConfigResult
import dev.heems.labdeck.net.LanConfig
import dev.heems.labdeck.net.LanPolicy
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.labDeckStore by preferencesDataStore(name = "labdeck")

data class LabSettings(
    val themeMode: LabDeckThemeMode = LabDeckThemeMode.Dark,
    val materialYou: Boolean = false,
    val onboardingDone: Boolean = false,
    val probeHost: String = "",
    val vpnCidr: String = "",
    val suffixes: String = "lab, home.arpa, internal",
    val vpnConfirmed: Boolean = false,
    val autoAcceptSameKey: Boolean = true,
    val relayEnabled: Boolean = false,
    val servicesGrid: Boolean = true,
    val quietStartMinutes: Int? = null,
    val quietEndMinutes: Int? = null,
    val widgetServiceIds: List<String> = emptyList(),
    val wakeLabel: String = "",
    val wakeMac: String = "",
    val wakeBroadcast: String = "",
    val wakePort: Int = 9,
    val adguardServiceId: String = "",
    val adguardServiceName: String = "",
    val adguardPauseMinutes: Int = 30,
    val wakeDevices: String = "",
    val cleartextHosts: String = "",
    val wakeSelected: String = "",
    val flagSecure: Boolean = false,
    val appLock: Boolean = false,
    val demoMode: Boolean = false,
    val lockTimeoutMs: Long = 5 * 60_000,
    val reauthActions: Boolean = false,
    val outageGroups: String = "",
    val displayKeepAwake: String = "WHILE_PLUGGED_IN",
    val displayNight: Boolean = false,
    val displayPixelShift: Boolean = true,
    val displayRefreshSeconds: Int = 30,
) {
    fun isDark(configuration: Configuration): Boolean = when (themeMode) {
        LabDeckThemeMode.Dark -> true
        LabDeckThemeMode.Light -> false
        LabDeckThemeMode.System ->
            configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    fun toPolicy(): LanPolicy {
        val parsed = suffixes.split(',', '\n')
            .map { it.trim().trim('.') }
            .filter { it.isNotEmpty() }
            .map { it.lowercase() }
            .toSet()
        val names = parsed.map { LanConfig.suffix(it) }
            .filter { it.result == ConfigResult.VALID }
            .mapNotNull { it.canonical }
            .toSet()
            .ifEmpty { LanPolicy.DEFAULT_SUFFIXES }
        val texts = vpnCidr.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        val vpn = LanConfig.vpnList(texts, confirmed = vpnConfirmed)
        val cidrs = if (vpn.result == ConfigResult.VALID) {
            vpn.canonicalList.orEmpty().mapNotNull(Cidr::parse)
        } else {
            emptyList()
        }
        return LanPolicy(suffixes = names, vpnCidrs = cidrs)
    }
}

class SettingsStore(context: Context) {
    private val store = context.applicationContext.labDeckStore

    val flow: Flow<LabSettings> = store.data.map { prefs ->
        LabSettings(
            themeMode = prefs[Keys.theme]?.let { runCatching { LabDeckThemeMode.valueOf(it) }.getOrNull() }
                ?: LabDeckThemeMode.Dark,
            materialYou = prefs[Keys.materialYou] ?: false,
            onboardingDone = prefs[Keys.onboarding] ?: false,
            probeHost = prefs[Keys.probe] ?: "",
            vpnCidr = prefs[Keys.vpn] ?: "",
            suffixes = prefs[Keys.suffixes] ?: "lab, home.arpa, internal",
            vpnConfirmed = prefs[Keys.vpnConfirmed] ?: false,
            autoAcceptSameKey = prefs[Keys.autoAcceptSameKey] ?: true,
            relayEnabled = prefs[Keys.relayEnabled] ?: false,
            servicesGrid = prefs[Keys.servicesGrid] ?: true,
            quietStartMinutes = prefs[Keys.quietStartMinutes] ?: parseQuietClock(prefs[Keys.quietStart]),
            quietEndMinutes = prefs[Keys.quietEndMinutes] ?: parseQuietClock(prefs[Keys.quietEnd]),
            widgetServiceIds = prefs[Keys.widgetServices].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(4),
            wakeLabel = prefs[Keys.wakeLabel].orEmpty(),
            wakeMac = prefs[Keys.wakeMac].orEmpty(),
            wakeBroadcast = prefs[Keys.wakeBroadcast].orEmpty(),
            wakePort = prefs[Keys.wakePort] ?: 9,
            adguardServiceId = prefs[Keys.adguardServiceId].orEmpty(),
            adguardServiceName = prefs[Keys.adguardServiceName].orEmpty(),
            adguardPauseMinutes = prefs[Keys.adguardPauseMinutes] ?: 30,
            wakeDevices = prefs[Keys.wakeDevices].orEmpty(),
            cleartextHosts = prefs[Keys.cleartextHosts].orEmpty(),
            wakeSelected = prefs[Keys.wakeSelected].orEmpty(),
            flagSecure = prefs[Keys.flagSecure] ?: false,
            appLock = prefs[Keys.appLock] ?: false,
            demoMode = prefs[Keys.demoMode] ?: false,
            lockTimeoutMs = prefs[Keys.lockTimeoutMs] ?: 5 * 60_000L,
            reauthActions = prefs[Keys.reauthActions] ?: false,
            outageGroups = prefs[Keys.outageGroups].orEmpty(),
            displayKeepAwake = prefs[Keys.displayKeepAwake] ?: "WHILE_PLUGGED_IN",
            displayNight = prefs[Keys.displayNight] ?: false,
            displayPixelShift = prefs[Keys.displayPixelShift] ?: true,
            displayRefreshSeconds = dev.heems.labdeck.display.displayRefreshSeconds(prefs[Keys.displayRefreshSeconds] ?: 30),
        )
    }

    fun readNow(): LabSettings = runBlocking { flow.first() }

    suspend fun setTheme(mode: LabDeckThemeMode) = edit { it[Keys.theme] = mode.name }
    suspend fun setMaterialYou(enabled: Boolean) = edit { it[Keys.materialYou] = enabled }
    suspend fun setOnboardingDone(done: Boolean) = edit { it[Keys.onboarding] = done }
    suspend fun setProbe(host: String) = edit {
        if (validateProbeHost(host) != null) return@edit
        it[Keys.probe] = host.trim()
    }
    suspend fun setVpn(cidr: String, confirmed: Boolean) = edit {
        it[Keys.vpn] = cidr.trim()
        it[Keys.vpnConfirmed] = confirmed
    }
    suspend fun setSuffixes(value: String) = edit { it[Keys.suffixes] = value.trim() }
    suspend fun setAutoAcceptSameKey(enabled: Boolean) = edit { it[Keys.autoAcceptSameKey] = enabled }
    suspend fun setRelayEnabled(enabled: Boolean) = edit { it[Keys.relayEnabled] = enabled }
    suspend fun setServicesGrid(grid: Boolean) = edit { it[Keys.servicesGrid] = grid }
    suspend fun historyMaintainedAt(): Long = store.data.first()[Keys.historyMaintainedAt] ?: 0L

    suspend fun setHistoryMaintainedAt(at: Long) = edit { it[Keys.historyMaintainedAt] = at }

    suspend fun clearAll() = edit { it.clear() }

    suspend fun setWidgetServices(ids: List<String>) = edit {
        it[Keys.widgetServices] = ids.take(4).joinToString(",")
    }

    suspend fun setWake(label: String, mac: String, broadcast: String, port: Int) = edit {
        it[Keys.wakeLabel] = label.trim().take(40)
        it[Keys.wakeMac] = mac.trim()
        it[Keys.wakeBroadcast] = broadcast.trim()
        it[Keys.wakePort] = port
    }

    suspend fun setAdGuard(serviceId: String, pauseMinutes: Int, serviceName: String = "") = edit {
        it[Keys.adguardServiceId] = serviceId
        it[Keys.adguardServiceName] = serviceName.trim().take(40)
        it[Keys.adguardPauseMinutes] = pauseMinutes.coerceIn(10, 60)
    }

    suspend fun setCleartextHost(hostPort: String, allowed: Boolean) = edit { prefs ->
        val current = prefs[Keys.cleartextHosts].orEmpty().split('\n').map { host -> host.trim() }.filter { host -> host.isNotEmpty() }.toMutableSet()
        if (allowed) current += hostPort.trim() else current -= hostPort.trim()
        prefs[Keys.cleartextHosts] = current.joinToString("\n")
    }

    suspend fun setFlagSecure(enabled: Boolean) = edit { it[Keys.flagSecure] = enabled }
    suspend fun setAppLock(enabled: Boolean) = edit { it[Keys.appLock] = enabled }
    suspend fun setDemoMode(enabled: Boolean) = edit { it[Keys.demoMode] = enabled }
    suspend fun setLockTimeoutMs(timeoutMs: Long) = edit { it[Keys.lockTimeoutMs] = timeoutMs }
    suspend fun setReauthActions(enabled: Boolean) = edit { it[Keys.reauthActions] = enabled }
    suspend fun setOutageGroups(encoded: String) = edit { it[Keys.outageGroups] = encoded }
    suspend fun setDisplayKeepAwake(policy: String) = edit {
        it[Keys.displayKeepAwake] = dev.heems.labdeck.display.DisplayKeepAwake.parse(policy).name
    }
    suspend fun setDisplayNight(enabled: Boolean) = edit { it[Keys.displayNight] = enabled }
    suspend fun setDisplayPixelShift(enabled: Boolean) = edit { it[Keys.displayPixelShift] = enabled }
    suspend fun setDisplayRefreshSeconds(seconds: Int) = edit {
        it[Keys.displayRefreshSeconds] = dev.heems.labdeck.display.displayRefreshSeconds(seconds)
    }

    suspend fun setWakeDevices(encoded: String, selectedId: String) = edit {
        it[Keys.wakeDevices] = encoded
        it[Keys.wakeSelected] = selectedId
    }

    suspend fun setQuietHours(startMinutes: Int?, endMinutes: Int?) = edit {
        val start = startMinutes?.takeIf { it in 0..1439 }
        val end = endMinutes?.takeIf { it in 0..1439 }
        if (start == null) it.remove(Keys.quietStartMinutes) else it[Keys.quietStartMinutes] = start
        if (end == null) it.remove(Keys.quietEndMinutes) else it[Keys.quietEndMinutes] = end
        it.remove(Keys.quietStart)
        it.remove(Keys.quietEnd)
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        store.edit(block)
    }

    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val materialYou = booleanPreferencesKey("material_you")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val probe = stringPreferencesKey("probe_host")
        val vpn = stringPreferencesKey("vpn_cidr")
        val vpnConfirmed = booleanPreferencesKey("vpn_confirmed")
        val suffixes = stringPreferencesKey("suffixes")
        val autoAcceptSameKey = booleanPreferencesKey("auto_accept_same_key")
        val relayEnabled = booleanPreferencesKey("websocket_relay")
        val servicesGrid = booleanPreferencesKey("services_grid")
        val quietStart = stringPreferencesKey("quiet_start")
        val quietEnd = stringPreferencesKey("quiet_end")
        val quietStartMinutes = intPreferencesKey("quiet_start_minutes")
        val quietEndMinutes = intPreferencesKey("quiet_end_minutes")
        val historyMaintainedAt = longPreferencesKey("history_maintained_at")
        val widgetServices = stringPreferencesKey("widget_services")
        val wakeLabel = stringPreferencesKey("wake_label")
        val wakeMac = stringPreferencesKey("wake_mac")
        val wakeBroadcast = stringPreferencesKey("wake_broadcast")
        val wakePort = intPreferencesKey("wake_port")
        val adguardServiceId = stringPreferencesKey("adguard_service")
        val adguardServiceName = stringPreferencesKey("adguard_service_name")
        val adguardPauseMinutes = intPreferencesKey("adguard_pause_minutes")
        val wakeDevices = stringPreferencesKey("wake_devices")
        val cleartextHosts = stringPreferencesKey("cleartext_hosts")
        val wakeSelected = stringPreferencesKey("wake_selected")
        val flagSecure = booleanPreferencesKey("flag_secure")
        val appLock = booleanPreferencesKey("app_lock")
        val demoMode = booleanPreferencesKey("demo_mode")
        val lockTimeoutMs = longPreferencesKey("lock_timeout_ms")
        val reauthActions = booleanPreferencesKey("reauth_actions")
        val outageGroups = stringPreferencesKey("outage_groups")
        val displayKeepAwake = stringPreferencesKey("display_keep_awake")
        val displayNight = booleanPreferencesKey("display_night")
        val displayPixelShift = booleanPreferencesKey("display_pixel_shift")
        val displayRefreshSeconds = intPreferencesKey("display_refresh_seconds")
    }
}
