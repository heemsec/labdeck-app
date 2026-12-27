package dev.heems.labdeck.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.R
import dev.heems.labdeck.checks.Status
import dev.heems.labdeck.ui.theme.LabDeckDesign
import dev.heems.labdeck.ui.theme.LabDeckStatusColors

@Composable
fun StatusChip(status: Status, modifier: Modifier = Modifier, count: Int? = null) {
    val palette = LabDeckDesign.status
    val colors = colorsFor(status, palette)
    val shape = when (status) {
        Status.UP -> RoundedCornerShape(percent = 50)
        Status.SLOW -> RoundedCornerShape(8.dp)
        Status.DOWN -> RoundedCornerShape(4.dp)
        Status.UNKNOWN -> RoundedCornerShape(percent = 50)
    }
    val icon = when (status) {
        Status.UP -> R.drawable.ic_check_circle
        Status.SLOW -> R.drawable.ic_schedule
        Status.DOWN -> R.drawable.ic_error_filled
        Status.UNKNOWN -> R.drawable.ic_help
    }
    val word = when (status) {
        Status.UP -> "Up"
        Status.SLOW -> "Slow"
        Status.DOWN -> "Down"
        Status.UNKNOWN -> "Unknown"
    }
    Row(
        modifier = modifier
            .then(
                if (status == Status.UNKNOWN) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = colors.foreground,
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                            ),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    }
                } else {
                    Modifier.border(0.dp, Color.Transparent, shape)
                },
            )
            .background(colors.background, shape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = colors.foreground,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = if (count == null) word else "$count $word",
            color = colors.foreground,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private data class ChipColors(val foreground: Color, val background: Color)

private fun colorsFor(status: Status, palette: LabDeckStatusColors): ChipColors = when (status) {
    Status.UP -> ChipColors(palette.upForeground, palette.upBackground)
    Status.SLOW -> ChipColors(palette.slowForeground, palette.slowBackground)
    Status.DOWN -> ChipColors(palette.downForeground, palette.downBackground)
    Status.UNKNOWN -> ChipColors(palette.unknownForeground, palette.unknownBackground)
}
