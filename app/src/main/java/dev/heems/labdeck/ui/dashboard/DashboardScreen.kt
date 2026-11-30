package dev.heems.labdeck.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.heems.labdeck.R
import dev.heems.labdeck.ui.SectionMessage
import dev.heems.labdeck.ui.navigation.Destination
import dev.heems.labdeck.ui.navigation.outlinedIcon
import dev.heems.labdeck.ui.theme.LabDeckTheme

@Composable
fun DashboardScreen(modifier: Modifier = Modifier) {
    SectionMessage(
        title = stringResource(R.string.nav_dashboard),
        body = stringResource(R.string.dashboard_empty),
        icon = painterResource(Destination.Dashboard.outlinedIcon()),
        modifier = modifier,
    )
}

@Preview
@Composable
private fun DashboardScreenPreview() {
    LabDeckTheme {
        DashboardScreen()
    }
}
