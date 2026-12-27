package dev.heems.labdeck.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun LabDeckTheme(
    themeMode: LabDeckThemeMode = LabDeckThemeMode.Dark,
    useMaterialYou: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        LabDeckThemeMode.Dark -> true
        LabDeckThemeMode.Light -> false
        LabDeckThemeMode.System -> isSystemInDarkTheme()
    }
    val fixed = if (dark) labDeckDarkColorScheme() else labDeckLightColorScheme()
    val status = if (dark) LabDeckStatus.dark else LabDeckStatus.light
    val colorScheme = if (useMaterialYou) {
        val context = LocalContext.current
        val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dynamic.withLockedErrorColors(fixed)
    } else {
        fixed
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val lightBars = colorScheme.background.luminance() > 0.5f
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
            window.decorView.setBackgroundColor(colorScheme.background.toArgb())
        }
    }

    CompositionLocalProvider(
        LocalLabDeckSpacingProvider provides LabDeckSpacing(),
        LocalLabDeckStatusColorsProvider provides status,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LabDeckTypography,
            shapes = LabDeckShapes,
        ) {
            // MaterialTheme does not set LocalContentColor. Without this Surface,
            // Text defaults to black and disappears on the dark lock screen.
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = colorScheme.background,
                contentColor = colorScheme.onBackground,
                content = content,
            )
        }
    }
}

/**
 * Dynamic color may restyle brand and surface roles. Error stays on the
 * fixed palette so a wallpaper cannot recolor a down state.
 */
private fun ColorScheme.withLockedErrorColors(locked: ColorScheme) = copy(
    error = locked.error,
    onError = locked.onError,
    errorContainer = locked.errorContainer,
    onErrorContainer = locked.onErrorContainer,
)

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) {
            return current
        }
        current = current.baseContext
    }
    return null
}
