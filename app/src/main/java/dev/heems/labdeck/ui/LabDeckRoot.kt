package dev.heems.labdeck.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.window.core.layout.WindowSizeClass
import dev.heems.labdeck.ui.dashboard.DashboardScreen
import dev.heems.labdeck.ui.devices.DevicesScreen
import dev.heems.labdeck.ui.navigation.Destination
import dev.heems.labdeck.ui.navigation.filledIcon
import dev.heems.labdeck.ui.navigation.outlinedIcon
import dev.heems.labdeck.ui.navigation.titleRes
import dev.heems.labdeck.ui.settings.SettingsScreen
import dev.heems.labdeck.ui.theme.LabDeckTheme
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import dev.heems.labdeck.ui.tools.ToolsScreen

@Composable
fun LabDeckRoot() {
    var destinationName by rememberSaveable { mutableStateOf(Destination.Dashboard.name) }
    var themeModeName by rememberSaveable { mutableStateOf(LabDeckThemeMode.Dark.name) }
    var useMaterialYou by rememberSaveable { mutableStateOf(false) }
    val destination = Destination.valueOf(destinationName)
    val themeMode = LabDeckThemeMode.valueOf(themeModeName)

    LabDeckTheme(
        themeMode = themeMode,
        useMaterialYou = useMaterialYou,
    ) {
        val itemColors = NavigationSuiteDefaults.itemColors(
            navigationBarItemColors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            navigationRailItemColors = NavigationRailItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
        NavigationSuiteScaffold(
            layoutType = labDeckNavigationSuiteType(),
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            navigationSuiteColors = NavigationSuiteDefaults.colors(
                navigationBarContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                navigationRailContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            navigationSuiteItems = {
                Destination.entries.forEach { item ->
                    val selected = destination == item
                    item(
                        selected = selected,
                        onClick = { destinationName = item.name },
                        icon = {
                            Icon(
                                painter = painterResource(
                                    if (selected) item.filledIcon() else item.outlinedIcon(),
                                ),
                                contentDescription = null,
                            )
                        },
                        label = {
                            val label = stringResource(item.titleRes())
                            Text(
                                text = label,
                                style = if (selected) {
                                    MaterialTheme.typography.titleMedium
                                } else {
                                    MaterialTheme.typography.labelLarge
                                },
                            )
                        },
                        colors = itemColors,
                    )
                }
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                when (destination) {
                    Destination.Dashboard -> DashboardScreen(Modifier.fillMaxWidth())
                    Destination.Devices -> DevicesScreen(Modifier.fillMaxWidth())
                    Destination.Tools -> ToolsScreen(Modifier.fillMaxWidth())
                    Destination.Settings -> SettingsScreen(
                        themeMode = themeMode,
                        onThemeModeChange = { themeModeName = it.name },
                        useMaterialYou = useMaterialYou,
                        onUseMaterialYouChange = { useMaterialYou = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Bar when the window is short, narrow, or tabletop. Rail otherwise.
 * Expanded width stays a rail, not a drawer.
 */
@Composable
private fun labDeckNavigationSuiteType(): NavigationSuiteType {
    val info = currentWindowAdaptiveInfoV2()
    val size = info.windowSizeClass
    val compact = !size.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) ||
        !size.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND) ||
        info.windowPosture.isTabletop
    return if (compact) NavigationSuiteType.NavigationBar else NavigationSuiteType.NavigationRail
}

@Preview(name = "Phone", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = 0xFF14121A)
@Composable
private fun LabDeckRootPhonePreview() {
    LabDeckRoot()
}

@Preview(name = "Unfolded", widthDp = 840, heightDp = 720, showBackground = true, backgroundColor = 0xFF14121A)
@Composable
private fun LabDeckRootUnfoldedPreview() {
    LabDeckRoot()
}
