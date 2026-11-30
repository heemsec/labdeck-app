package dev.heems.labdeck.ui

import androidx.compose.runtime.staticCompositionLocalOf
import dev.heems.labdeck.AppContainer

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer is missing. Provide it from the activity.")
}
