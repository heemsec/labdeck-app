package dev.heems.labdeck.ui.devices

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.heems.labdeck.R
import dev.heems.labdeck.ui.SectionMessage
import dev.heems.labdeck.ui.navigation.Destination
import dev.heems.labdeck.ui.navigation.outlinedIcon

@Composable
fun DevicesScreen(modifier: Modifier = Modifier) {
    SectionMessage(
        title = stringResource(R.string.nav_devices),
        body = stringResource(R.string.devices_empty),
        icon = painterResource(Destination.Devices.outlinedIcon()),
        modifier = modifier,
    )
}
