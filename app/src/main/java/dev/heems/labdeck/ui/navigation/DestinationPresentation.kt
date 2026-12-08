package dev.heems.labdeck.ui.navigation

import androidx.annotation.DrawableRes
import dev.heems.labdeck.R

internal fun Destination.titleRes(): Int = when (this) {
    Destination.Dashboard -> R.string.nav_dashboard
    Destination.Services -> R.string.nav_services
    Destination.Devices -> R.string.nav_devices
    Destination.Tools -> R.string.nav_tools
    Destination.Settings -> R.string.nav_settings
}

@DrawableRes
internal fun Destination.outlinedIcon(): Int = when (this) {
    Destination.Dashboard -> R.drawable.ic_dashboard
    Destination.Services -> R.drawable.ic_dns
    Destination.Devices -> R.drawable.ic_devices
    Destination.Tools -> R.drawable.ic_handyman
    Destination.Settings -> R.drawable.ic_settings
}

@DrawableRes
internal fun Destination.filledIcon(): Int = when (this) {
    Destination.Dashboard -> R.drawable.ic_dashboard_filled
    Destination.Services -> R.drawable.ic_dns
    Destination.Devices -> R.drawable.ic_devices_filled
    Destination.Tools -> R.drawable.ic_handyman_filled
    Destination.Settings -> R.drawable.ic_settings_filled
}
