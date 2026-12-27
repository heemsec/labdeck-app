package dev.heems.labdeck.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import android.content.Intent
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.ShortcutEntryActivity
import dev.heems.labdeck.ui.shortcuts.ACTION_OPEN_DESTINATION
import dev.heems.labdeck.ui.shortcuts.ACTION_OPEN_SERVICE
import dev.heems.labdeck.ui.shortcuts.EXTRA_DESTINATION
import dev.heems.labdeck.ui.shortcuts.EXTRA_SERVICE_ID
import dev.heems.labdeck.ui.theme.labDeckDarkColorScheme
import dev.heems.labdeck.ui.theme.labDeckLightColorScheme
import androidx.glance.appwidget.GlanceAppWidgetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LabDeckWidget : GlanceAppWidget() {
    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val MEDIUM = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as LabDeckApplication
        val initial = withContext(Dispatchers.IO) { readSnapshot(app) }
        val pickedIds = glancePicks(context, id)
        val openApp = actionStartActivity(
            Intent(context, ShortcutEntryActivity::class.java)
                .setAction(ACTION_OPEN_DESTINATION)
                .putExtra(EXTRA_DESTINATION, "Dashboard"),
        )
        provideContent {
            val services by app.container.repository.services.collectAsState(initial = emptyList())
            val results by app.container.repository.latestResults.collectAsState(initial = emptyList())
            val settings by app.container.settings.flow.collectAsState(initial = app.container.settings.readNow())
            val phase by app.container.engine.phase.collectAsState(initial = dev.heems.labdeck.checks.CheckPhase())
            val demoServices = if (settings.demoMode) dev.heems.labdeck.data.SampleCatalog.services(context) else services
            val demoResults = if (settings.demoMode) {
                dev.heems.labdeck.data.SampleCatalog.results(demoServices)
            } else {
                results.associateBy { it.targetId }
            }
            val picked = if (settings.demoMode) demoServices.map { it.id } else pickedIds.ifEmpty { settings.widgetServiceIds }
            val snapshot = if (!settings.demoMode && services.isEmpty() && results.isEmpty()) {
                initial.copy(verdict = if (widgetIsAway(phase.home, phase.vpn, phase.permitted)) WidgetVerdict.AWAY else initial.verdict)
            } else {
                widgetSnapshot(
                    demoServices,
                    demoResults,
                    picked,
                    System.currentTimeMillis(),
                    away = !settings.demoMode && widgetIsAway(phase.home, phase.vpn, phase.permitted),
                )
            }
            val verdict = snapshot.verdict.name.replace('_', ' ')
            val asOf = asOfLabel(snapshot.lastCheckAt)
            GlanceTheme(colors = androidx.glance.material3.ColorProviders(labDeckLightColorScheme(), labDeckDarkColorScheme())) {
                Column(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.surface).padding(12.dp).clickable(openApp)) {
                    Text(
                        "${snapshot.upCount}/${snapshot.total} up",
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontFamily = FontFamily.Monospace),
                    )
                    Text(verdict, style = TextStyle(color = statusInk(snapshot.verdict)))
                    if (asOf.isNotBlank()) {
                        Text(
                            asOf,
                            style = TextStyle(
                                color = if (snapshot.stale) statusInk(snapshot.verdict) else GlanceTheme.colors.onSurfaceVariant,
                            ),
                        )
                    }
                    snapshot.rows.take(widgetRowBudget(LocalSize.current.height.value)).forEach { row ->
                            val open = actionStartActivity(
                                Intent(context, ShortcutEntryActivity::class.java)
                                    .setAction(ACTION_OPEN_SERVICE)
                                    .putExtra(EXTRA_SERVICE_ID, row.id),
                            )
                            Text(
                                "${row.name}  ${row.status}",
                                modifier = GlanceModifier.clickable(open),
                                style = TextStyle(color = GlanceTheme.colors.onSurface),
                            )
                        }
                    }
                }
            }
        }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent {
            GlanceTheme(colors = androidx.glance.material3.ColorProviders(labDeckLightColorScheme(), labDeckDarkColorScheme())) {
                Text(WidgetSnapshot.SAMPLE.rows.joinToString { it.name })
            }
        }
    }
}

private suspend fun readSnapshot(app: LabDeckApplication): WidgetSnapshot {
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
    return widgetSnapshot(
        services,
        latest,
        picked,
        System.currentTimeMillis(),
        away = widgetIsAway(phase.home, phase.vpn, phase.permitted),
    )
}

private suspend fun glancePicks(context: Context, id: GlanceId): List<String> = runCatching {
    val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
    WidgetPicks(context).get(widgetId)
}.getOrDefault(emptyList())

private fun statusInk(verdict: WidgetVerdict): androidx.glance.unit.ColorProvider {
    val ink = when (verdict) {
        WidgetVerdict.ALL_UP -> WidgetInks.up
        WidgetVerdict.DEGRADED, WidgetVerdict.DOWN -> WidgetInks.down
        WidgetVerdict.STALE -> WidgetInks.slow
        else -> WidgetInks.unknown
    }
    return androidx.glance.color.ColorProvider(
        day = androidx.compose.ui.graphics.Color(ink.day),
        night = androidx.compose.ui.graphics.Color(ink.night),
    )
}

class LabDeckWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = LabDeckWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val picks = WidgetPicks(context)
        appWidgetIds.forEach { picks.remove(it) }
        super.onDeleted(context, appWidgetIds)
    }
}
