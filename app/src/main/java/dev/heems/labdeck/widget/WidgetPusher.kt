package dev.heems.labdeck.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import dev.heems.labdeck.LabDeckApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object WidgetPusher {
    private val clock = WidgetPushClock()

    fun maybePush(context: Context, hash: Int, force: Boolean) {
        pushWidget(clock, System.currentTimeMillis(), hash, force) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { LabDeckWidget().updateAll(context.applicationContext) }
            }
        }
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
    WidgetPusher.maybePush(app, snapshot.hashCode(), force)
}
