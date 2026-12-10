package com.cbztagger.app.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E40AF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF93C5FD),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF042F2E),
)

@Composable
private fun animateSchemeColor(target: Color): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 220),
        label = "themeColor",
    )
    return animated
}

@Composable
private fun ColorScheme.animated(): ColorScheme = copy(
    primary = animateSchemeColor(primary),
    onPrimary = animateSchemeColor(onPrimary),
    primaryContainer = animateSchemeColor(primaryContainer),
    onPrimaryContainer = animateSchemeColor(onPrimaryContainer),
    secondary = animateSchemeColor(secondary),
    onSecondary = animateSchemeColor(onSecondary),
    secondaryContainer = animateSchemeColor(secondaryContainer),
    onSecondaryContainer = animateSchemeColor(onSecondaryContainer),
    tertiary = animateSchemeColor(tertiary),
    onTertiary = animateSchemeColor(onTertiary),
    tertiaryContainer = animateSchemeColor(tertiaryContainer),
    onTertiaryContainer = animateSchemeColor(onTertiaryContainer),
    background = animateSchemeColor(background),
    onBackground = animateSchemeColor(onBackground),
    surface = animateSchemeColor(surface),
    onSurface = animateSchemeColor(onSurface),
    surfaceVariant = animateSchemeColor(surfaceVariant),
    onSurfaceVariant = animateSchemeColor(onSurfaceVariant),
    surfaceContainerLowest = animateSchemeColor(surfaceContainerLowest),
    surfaceContainerLow = animateSchemeColor(surfaceContainerLow),
    surfaceContainer = animateSchemeColor(surfaceContainer),
    surfaceContainerHigh = animateSchemeColor(surfaceContainerHigh),
    surfaceContainerHighest = animateSchemeColor(surfaceContainerHighest),
    outline = animateSchemeColor(outline),
    outlineVariant = animateSchemeColor(outlineVariant),
    error = animateSchemeColor(error),
    onError = animateSchemeColor(onError),
    errorContainer = animateSchemeColor(errorContainer),
    onErrorContainer = animateSchemeColor(onErrorContainer),
)

@Composable
fun ComicTagTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val appContext = LocalContext.current.applicationContext
    val targetScheme = remember(appContext, darkTheme) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(appContext) else dynamicLightColorScheme(appContext)
            }
            darkTheme -> DarkColors
            else -> LightColors
        }
    }

    MaterialTheme(
        colorScheme = targetScheme.animated(),
        content = content,
    )
}
