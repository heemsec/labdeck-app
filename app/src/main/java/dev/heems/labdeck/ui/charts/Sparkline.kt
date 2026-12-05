package dev.heems.labdeck.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.checks.Status
import dev.heems.labdeck.ui.theme.LabDeckDesign

@Composable
fun Sparkline(
    samples: List<Long?>,
    status: Status,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val palette = LabDeckDesign.status
    val color = when (status) {
        Status.SLOW -> palette.slowForeground
        Status.DOWN -> palette.downForeground
        Status.UNKNOWN -> palette.unknownForeground
        Status.UP -> palette.upForeground
    }
    val tap = if (onClick == null) modifier else modifier.clickable(onClick = onClick)
    Canvas(tap.fillMaxWidth().height(36.dp)) {
        val values = samples.mapIndexedNotNull { index, value -> value?.let { index to it } }
        if (values.size < 2) return@Canvas
        val max = values.maxOf { it.second }.coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { drawn, (index, value) ->
            val x = index.toFloat() / samples.lastIndex.coerceAtLeast(1) * size.width
            val y = size.height - (value.toFloat() / max) * size.height
            if (drawn == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 3f, cap = StrokeCap.Round))
        val last = values.last()
        drawCircle(
            color,
            radius = 4f,
            center = Offset(
                last.first.toFloat() / samples.lastIndex * size.width,
                size.height - (last.second.toFloat() / max) * size.height,
            ),
        )
    }
}

@Composable
fun UptimeBars(statuses: List<String>, modifier: Modifier = Modifier) {
    val palette = LabDeckDesign.status
    Canvas(modifier.fillMaxWidth().height(28.dp)) {
        if (statuses.isEmpty()) return@Canvas
        val gap = 3f
        val width = (size.width - gap * (statuses.size - 1)).coerceAtLeast(1f) / statuses.size
        statuses.forEachIndexed { index, status ->
            val color = when (status) {
                "UP" -> palette.upForeground
                "SLOW" -> palette.slowForeground
                "DOWN" -> palette.downForeground
                else -> palette.unknownForeground
            }
            drawRect(color, topLeft = Offset(index * (width + gap), 0f), size = androidx.compose.ui.geometry.Size(width, size.height))
        }
    }
}
