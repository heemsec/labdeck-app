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
import androidx.glance.unit.ColorProvider
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.ui.theme.labDeckDarkColorScheme
import dev.heems.labdeck.ui.theme.labDeckLightColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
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
        provideContent {
            val live by app.container.repository.services.collectAsState(initial = emptyList())
            val snapshot = if (live.isEmpty()) initial else initial.copy(total = live.size.coerceAtLeast(initial.total))
            GlanceTheme(colors = androidx.glance.material3.ColorProviders(labDeckLightColorScheme(), labDeckDarkColorScheme())) {
                Column(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.surface).padding(12.dp)) {
                    Text(
                        "${snapshot.upCount}/${snapshot.total} up",
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontFamily = FontFamily.Monospace),
                    )
                    Text(snapshot.verdict.name.replace('_', ' '), style = TextStyle(color = statusColor(snapshot)))
                    if (LocalSize.current != SMALL) {
                        snapshot.rows.forEach { row ->
                            Text("${row.name}  ${row.status}", style = TextStyle(color = GlanceTheme.colors.onSurface))
                        }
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
    val services = app.container.repository.servicesOnce()
    val latest = app.container.repository.latestOnce().associateBy { it.targetId }
    val picked = app.container.settings.readNow().widgetServiceIds
    return widgetSnapshot(services, latest, picked, System.currentTimeMillis(), away = false)
}

private fun statusColor(snapshot: WidgetSnapshot): ColorProvider = when (snapshot.verdict) {
    WidgetVerdict.ALL_UP -> ColorProvider(androidx.compose.ui.graphics.Color(0xFF8FD3C1))
    WidgetVerdict.DEGRADED, WidgetVerdict.DOWN -> ColorProvider(androidx.compose.ui.graphics.Color(0xFFF48C84))
    else -> ColorProvider(androidx.compose.ui.graphics.Color(0xFFA3A4AB))
}

class LabDeckWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = LabDeckWidget()
}
