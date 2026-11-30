package dev.heems.labdeck.ui.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.R
import dev.heems.labdeck.net.tls.LanGateRelay
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.SectionMessage
import dev.heems.labdeck.ui.navigation.Destination
import dev.heems.labdeck.ui.navigation.outlinedIcon

@Composable
fun ToolsScreen(modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    Column(modifier) {
        SectionMessage(
            title = stringResource(R.string.nav_tools),
            body = stringResource(R.string.tools_empty),
            icon = painterResource(Destination.Tools.outlinedIcon()),
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(
            text = "WebSocket relay test\n${LanGateRelay.status(container.settings.readNow().relayEnabled)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}
