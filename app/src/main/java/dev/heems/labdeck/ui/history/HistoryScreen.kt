package dev.heems.labdeck.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.checks.HistoryWindow
import dev.heems.labdeck.checks.Status
import dev.heems.labdeck.checks.historyView
import dev.heems.labdeck.data.CheckDailyEntity
import dev.heems.labdeck.data.CheckHourlyEntity
import dev.heems.labdeck.data.CheckSampleEntity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.charts.Sparkline
import dev.heems.labdeck.ui.charts.UptimeBars
import java.time.ZoneId

@Composable
fun HistoryScreen(
    service: ServiceEntity,
    samples: List<CheckSampleEntity>,
    hours: List<CheckHourlyEntity>,
    days: List<CheckDailyEntity>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onDiagnose: () -> Unit = {},
) {
    var windowName by rememberSaveable { mutableStateOf(HistoryWindow.LAST_24H.name) }
    val window = runCatching { HistoryWindow.valueOf(windowName) }.getOrDefault(HistoryWindow.LAST_24H)
    val view = historyView(window, System.currentTimeMillis(), ZoneId.systemDefault().id, samples, hours, days)
    val status = view.bars.lastOrNull()?.status?.let { runCatching { Status.valueOf(it) }.getOrNull() } ?: Status.UNKNOWN
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onClose) { Text("Close") }
        Text(service.name, style = MaterialTheme.typography.headlineSmall)
        Text(service.url, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onDiagnose) { Text("Diagnose") }
        Row {
            HistoryWindow.entries.forEach { choice ->
                TextButton(onClick = { windowName = choice.name }) {
                    Text(if (choice == window) "• ${choice.label}" else choice.label)
                }
            }
        }
        Text(
            view.uptimePct?.let { "Uptime ${it}%" } ?: "Uptime —",
            style = MaterialTheme.typography.titleSmall,
        )
        Text("Latency", style = MaterialTheme.typography.titleSmall)
        Sparkline(view.bars.map { it.latencyMs }, status, Modifier.fillMaxWidth())
        Text(window.label, style = MaterialTheme.typography.titleSmall)
        UptimeBars(view.bars.map { it.status }, Modifier.fillMaxWidth())
        if (view.bars.isEmpty()) {
            Text("No checks in this window. Raw samples cover 24 hours, hourly totals cover 90 days, and the daily tier is kept for 400 days.")
        }
    }
}
