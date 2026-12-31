package dev.heems.labdeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import dev.heems.labdeck.AppContainer

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer is missing. Provide it from the activity.")
}

val LocalReportSecrets = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
fun ReportSecrets(showing: Boolean) {
    val report = LocalReportSecrets.current
    DisposableEffect(showing) {
        report(showing)
        onDispose { if (showing) report(false) }
    }
}
