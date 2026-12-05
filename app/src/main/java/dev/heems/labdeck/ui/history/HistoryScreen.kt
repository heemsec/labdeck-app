package dev.heems.labdeck.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.checks.Status
import dev.heems.labdeck.data.CheckResultEntity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.charts.Sparkline
import dev.heems.labdeck.ui.charts.UptimeBars

@Composable
fun HistoryScreen(
    service: ServiceEntity,
    results: List<CheckResultEntity>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val newest = results.sortedBy { it.timestamp }.takeLast(48)
    val status = newest.lastOrNull()?.status?.let { runCatching { Status.valueOf(it) }.getOrNull() } ?: Status.UNKNOWN
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onClose) { Text("Close") }
        Text(service.name, style = MaterialTheme.typography.headlineSmall)
        Text(service.url, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Latency", style = MaterialTheme.typography.titleSmall)
        Sparkline(newest.map { it.latencyMs }, status, Modifier.fillMaxWidth())
        Text("Recent checks", style = MaterialTheme.typography.titleSmall)
        UptimeBars(newest.map { it.status }, Modifier.fillMaxWidth())
        if (newest.isEmpty()) {
            Text("No checks yet. LabDeck keeps raw samples for 7 days, hours for 90 days, and a daily tier for 400 days.")
        }
    }
}
