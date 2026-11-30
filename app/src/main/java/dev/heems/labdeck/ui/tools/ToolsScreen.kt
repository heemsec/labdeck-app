package dev.heems.labdeck.ui.tools

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.heems.labdeck.R
import dev.heems.labdeck.ui.SectionMessage
import dev.heems.labdeck.ui.navigation.Destination
import dev.heems.labdeck.ui.navigation.outlinedIcon

@Composable
fun ToolsScreen(modifier: Modifier = Modifier) {
    SectionMessage(
        title = stringResource(R.string.nav_tools),
        body = stringResource(R.string.tools_empty),
        icon = painterResource(Destination.Tools.outlinedIcon()),
        modifier = modifier,
    )
}
