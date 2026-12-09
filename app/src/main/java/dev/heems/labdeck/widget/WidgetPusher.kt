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
    val services = app.container.repository.servicesOnce()
    val latest = app.container.repository.latestOnce().associateBy { it.targetId }
    val picked = app.container.settings.readNow().widgetServiceIds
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
