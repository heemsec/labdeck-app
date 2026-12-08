package dev.heems.labdeck.ui.icons

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.R

@Composable
fun ServiceMark(
    iconKey: String,
    name: String,
    serviceId: String? = null,
    serviceUrl: String = "",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val user = serviceId?.let { FaviconStore.userFile(context, it) }?.takeIf { it.exists() }
    val favicon = serviceId?.let { id ->
        FaviconStore.faviconFile(context, id).takeIf { file ->
            file.exists() && (serviceUrl.isBlank() || FaviconStore.faviconHostMatches(context, id, serviceUrl))
        }
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        when {
            iconKey == "@monogram" && user == null -> Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            user != null -> androidx.compose.ui.viewinterop.AndroidView(
                factory = { android.widget.ImageView(it).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER } },
                update = { it.setImageBitmap(android.graphics.BitmapFactory.decodeFile(user.absolutePath)) },
                modifier = Modifier.fillMaxSize().padding(4.dp),
            )
            iconKey == "windows" -> Icon(
                painter = painterResource(if (dark) R.drawable.ic_desktop_windows_filled else R.drawable.ic_desktop_windows),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
            ServiceIcons.find(iconKey) != null -> {
                val icon = ServiceIcons.find(iconKey)!!
                androidx.compose.foundation.Image(
                    painter = painterResource(if (dark) icon.dark else icon.light),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                )
            }
            favicon != null -> androidx.compose.ui.viewinterop.AndroidView(
                factory = { android.widget.ImageView(it).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER } },
                update = { it.setImageBitmap(android.graphics.BitmapFactory.decodeFile(favicon.absolutePath)) },
                modifier = Modifier.fillMaxSize().padding(4.dp),
            )
            else -> Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
