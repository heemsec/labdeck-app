package dev.heems.labdeck.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import dev.heems.labdeck.LabDeckApplication
object WidgetPusher {
    private val clock = WidgetPushClock()
    private val lock = Any()

    suspend fun push(context: Context, hash: Int, force: Boolean) {
        val should = synchronized(lock) {
            pushWidget(clock, System.currentTimeMillis(), hash, force) {}
        }
        if (should) LabDeckWidget().updateAll(context.applicationContext)
    }
}

suspend fun pushWidgetFrom(app: LabDeckApplication, force: Boolean) {
    val demo = app.container.settings.readNow().demoMode
    val services = if (demo) {
        dev.heems.labdeck.data.SampleCatalog.services(app)
    } else {
        app.container.repository.servicesOnce()
    }
    val latest = if (demo) {
        dev.heems.labdeck.data.SampleCatalog.results(services)
    } else {
        app.container.repository.latestOnce().associateBy { it.targetId }
    }
    val picked = if (demo) services.map { it.id } else app.container.settings.readNow().widgetServiceIds
    val phase = app.container.engine.phase.value
    val snapshot = widgetSnapshot(
        services,
        latest,
        picked,
        System.currentTimeMillis(),
        away = widgetIsAway(phase.home, phase.vpn, phase.permitted),
    )
    WidgetPusher.push(app, snapshot.hashCode(), force)
}
