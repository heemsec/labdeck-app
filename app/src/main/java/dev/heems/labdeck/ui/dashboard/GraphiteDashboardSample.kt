package dev.heems.labdeck.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.checks.Status
import dev.heems.labdeck.ui.icons.ServiceMark
import dev.heems.labdeck.ui.status.StatusChip
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import dev.heems.labdeck.ui.theme.LabDeckTheme
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import dev.heems.labdeck.ui.theme.LabDeckType

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GraphiteDashboardSample(modifier: Modifier = Modifier) {
    Column(
        modifier
            .width(390.dp)
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Dashboard",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Surface(
            shape = LabDeckLargeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("2 / 3", style = LabDeckType.dataLarge, color = MaterialTheme.colorScheme.onSurface)
                    Column {
                        Text("1 not up", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Home",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusChip(Status.UP)
                    StatusChip(Status.SLOW)
                    StatusChip(Status.DOWN)
                    StatusChip(Status.UNKNOWN)
                }
            }
        }
        Text("Server", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        SampleCard("Router", "12 ms", Status.UP, "Router")
        SampleCard("Files", "840 ms", Status.SLOW, "Files")
        SampleCard("Cameras", "—", Status.DOWN, "Cameras")
    }
}

@Composable
private fun SampleCard(name: String, latency: String, status: Status, mark: String) {
    val down = status == Status.DOWN
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            if (down) 2.dp else 1.dp,
            if (down) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ServiceMark(iconKey = "", name = mark)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(latency, style = LabDeckType.dataMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Text("—", style = LabDeckType.dataSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusChip(status)
        }
    }
}

@Preview(name = "Graphite dark", widthDp = 390, showBackground = true, backgroundColor = 0xFF0F1012)
@Composable
private fun GraphiteDashboardDarkPreview() {
    LabDeckTheme(LabDeckThemeMode.Dark) { GraphiteDashboardSample() }
}

@Preview(name = "Graphite light", widthDp = 390, showBackground = true, backgroundColor = 0xFFF6F6F7)
@Composable
private fun GraphiteDashboardLightPreview() {
    LabDeckTheme(LabDeckThemeMode.Light) { GraphiteDashboardSample() }
}
