package dev.heems.labdeck.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.integrations.kuma.KumaStatusMap
import dev.heems.labdeck.integrations.kuma.KumaVerdict
import dev.heems.labdeck.ui.theme.LabDeckDesign
import dev.heems.labdeck.ui.theme.LabDeckStatus

@Composable
fun KumaBadge(verdict: KumaVerdict, modifier: Modifier = Modifier) {
    val word = KumaStatusMap.badgeWord(verdict)
    val dark = LabDeckDesign.status.upForeground == LabDeckStatus.dark.upForeground
    val (foreground, background) = when (verdict) {
        KumaVerdict.PENDING -> if (dark) Color(0xFFE8B86A) to Color(0xFF3A2A10) else Color(0xFF8A4B00) to Color(0xFFFFF1DE)
        KumaVerdict.MAINTENANCE -> if (dark) Color(0xFF9EBEFF) to Color(0xFF1A2744) else Color(0xFF0B3FA8) to Color(0xFFE5EEFF)
        KumaVerdict.DOWN -> LabDeckDesign.status.downForeground to LabDeckDesign.status.downBackground
        KumaVerdict.UP -> LabDeckDesign.status.upForeground to LabDeckDesign.status.upBackground
        KumaVerdict.UNKNOWN -> LabDeckDesign.status.unknownForeground to LabDeckDesign.status.unknownBackground
    }
    Row(
        modifier.background(background, RoundedCornerShape(percent = 50)).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(word, color = foreground, style = MaterialTheme.typography.labelMedium)
    }
}

fun kumaCountsTowardDown(verdict: KumaVerdict): Boolean = KumaStatusMap.countsTowardDown(verdict)

fun kumaRaisesAlert(verdict: KumaVerdict): Boolean = KumaStatusMap.raisesAlert(verdict)
