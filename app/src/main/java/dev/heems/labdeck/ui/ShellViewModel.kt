package dev.heems.labdeck.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.heems.labdeck.AppContainer
import dev.heems.labdeck.data.BlockedRequestEntity
import dev.heems.labdeck.data.LabSettings
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ShellViewModel(private val container: AppContainer) : ViewModel() {
    val settings: StateFlow<LabSettings> = container.settings.flow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        LabSettings(),
    )
    val blocked: StateFlow<List<BlockedRequestEntity>> = container.repository.blocked.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    fun setTheme(mode: LabDeckThemeMode) = viewModelScope.launch { container.settings.setTheme(mode) }
    fun setMaterialYou(enabled: Boolean) = viewModelScope.launch { container.settings.setMaterialYou(enabled) }
    fun setProbe(host: String) = viewModelScope.launch { container.settings.setProbe(host) }
    fun setVpn(cidr: String, confirmed: Boolean) = viewModelScope.launch { container.settings.setVpn(cidr, confirmed) }
    fun setSuffixes(value: String) = viewModelScope.launch { container.settings.setSuffixes(value) }
    fun finishOnboarding() = viewModelScope.launch { container.settings.setOnboardingDone(true) }
    fun setServicesGrid(grid: Boolean) = viewModelScope.launch { container.settings.setServicesGrid(grid) }
    fun setQuietHours(startMinutes: Int?, endMinutes: Int?) = viewModelScope.launch {
        container.settings.setQuietHours(startMinutes, endMinutes)
    }
    fun setDisplayKeepAwake(policy: String) = viewModelScope.launch { container.settings.setDisplayKeepAwake(policy) }
    fun setDisplayNight(enabled: Boolean) = viewModelScope.launch { container.settings.setDisplayNight(enabled) }
    fun setDisplayPixelShift(enabled: Boolean) = viewModelScope.launch { container.settings.setDisplayPixelShift(enabled) }
    fun setDisplayRefreshSeconds(seconds: Int) = viewModelScope.launch { container.settings.setDisplayRefreshSeconds(seconds) }

    companion object {
        fun factory(container: AppContainer) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ShellViewModel(container) as T
        }
    }
}

class DashboardViewModel(private val container: AppContainer) : ViewModel() {
    val services = container.repository.services.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val results = container.repository.latestResults.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val window = container.repository.window().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val phase = container.engine.phase

    fun refresh() = viewModelScope.launch { container.engine.checkAll() }
    fun recheck(id: String) = viewModelScope.launch { container.engine.recheck(id) }
    fun delete(id: String) = viewModelScope.launch {
        val existing = container.repository.servicesOnce().firstOrNull { it.id == id }
        val wasAdGuard = container.settings.readNow().adguardServiceId == id
        container.repository.delete(id)
        dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.invalidate(id)
        dev.heems.labdeck.data.deleteServiceProfile(container.applicationContext, id)
        existing?.let { service ->
            dev.heems.labdeck.widget.cleartextOriginToForget(service.url, null)?.let { origin ->
                container.settings.setCleartextHost(origin, false)
            }
            dev.heems.labdeck.net.tls.HostKey.from(service.url)?.let { key -> container.pins.remove(key) }
        }
        if (wasAdGuard) {
            container.settings.setAdGuard("", 30, "")
            container.secrets.remove(dev.heems.labdeck.security.SecretBox.ADGUARD)
            dev.heems.labdeck.widget.setTileEnabled(
                container.applicationContext,
                dev.heems.labdeck.widget.PauseTileService::class.java,
                false,
            )
        }
        dev.heems.labdeck.ui.icons.FaviconStore.clear(container.applicationContext, id)
        dev.heems.labdeck.ui.shortcuts.disableServiceShortcut(container.applicationContext, id)
        dev.heems.labdeck.ui.shortcuts.syncFavoriteShortcuts(
            container.applicationContext,
            container.repository.servicesOnce(),
        )
        dev.heems.labdeck.checks.cancelHomelabAlert(container.applicationContext, "target:$id")
        container.engine.reconcilePostedOutages()
    }
    fun setFavorite(service: ServiceEntity, favorite: Boolean) = viewModelScope.launch {
        container.repository.setFavorite(service, favorite)
        dev.heems.labdeck.ui.shortcuts.syncFavoriteShortcuts(
            container.applicationContext,
            container.repository.servicesOnce(),
        )
    }
    fun markOpened(id: String) = viewModelScope.launch { container.repository.markOpened(id) }
    fun clearRecents() = viewModelScope.launch { container.repository.clearRecents() }
    val rawWindow = container.repository.recentSamples().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun recent(id: String?) = if (id.isNullOrBlank()) {
        kotlinx.coroutines.flow.flowOf(emptyList<dev.heems.labdeck.data.CheckResultEntity>())
    } else {
        container.repository.recent(id)
    }
    fun samplesOf(id: String?) = if (id.isNullOrBlank()) {
        kotlinx.coroutines.flow.flowOf(emptyList<dev.heems.labdeck.data.CheckSampleEntity>())
    } else {
        container.repository.samplesOf(id)
    }
    fun hoursOf(id: String?) = if (id.isNullOrBlank()) {
        kotlinx.coroutines.flow.flowOf(emptyList<dev.heems.labdeck.data.CheckHourlyEntity>())
    } else {
        container.repository.hoursOf(id)
    }
    fun daysOf(id: String?) = if (id.isNullOrBlank()) {
        kotlinx.coroutines.flow.flowOf(emptyList<dev.heems.labdeck.data.CheckDailyEntity>())
    } else {
        container.repository.daysOf(id)
    }

    fun moveFavorite(services: List<ServiceEntity>, fromId: String, toId: String) = viewModelScope.launch {
        val favorites = services.filter { it.favorite }
        container.repository.saveOrder(dev.heems.labdeck.ui.services.reorderFavorites(favorites, fromId, toId))
        dev.heems.labdeck.ui.shortcuts.syncFavoriteShortcuts(container.applicationContext, container.repository.servicesOnce())
    }
    suspend fun save(service: ServiceEntity): dev.heems.labdeck.net.GateDecision {
        val previous = container.repository.servicesOnce().firstOrNull { it.id == service.id }
        return container.repository.save(service).also { decision ->
            if (decision.allowed && previous != null && previous.url != service.url) {
                dev.heems.labdeck.widget.cleartextOriginToForget(previous.url, service.url)?.let { origin ->
                    container.settings.setCleartextHost(origin, false)
                }
                dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.invalidate(service.id)
                if (container.settings.readNow().adguardServiceId == service.id) {
                    container.secrets.remove(dev.heems.labdeck.security.SecretBox.ADGUARD)
                }
            }
            dev.heems.labdeck.ui.shortcuts.syncFavoriteShortcuts(container.applicationContext, container.repository.servicesOnce())
        }
    }

    companion object {
        fun factory(container: AppContainer) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = DashboardViewModel(container) as T
        }
    }
}
