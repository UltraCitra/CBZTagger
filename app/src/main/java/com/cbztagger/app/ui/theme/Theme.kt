package com.cbztagger.app.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight

val LocalEInkMode = staticCompositionLocalOf { false }

private object NoOpIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            override fun ContentDrawScope.draw() {
                drawContent()
            }
        }

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0
}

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

private val EInkLightColors = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color.Black,
    onPrimaryContainer = Color.White,
    secondary = Color.Black,
    onSecondary = Color.White,
    secondaryContainer = Color.White,
    onSecondaryContainer = Color.Black,
    tertiary = Color.Black,
    onTertiary = Color.White,
    tertiaryContainer = Color.White,
    onTertiaryContainer = Color.Black,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceTint = Color.Transparent,
    surfaceVariant = Color.White,
    onSurfaceVariant = Color.Black,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color.Black,
    outlineVariant = Color.Black,
    inverseSurface = Color.Black,
    inverseOnSurface = Color.White,
    error = Color.Black,
    onError = Color.White,
    errorContainer = Color.White,
    onErrorContainer = Color.Black,
)

private val EInkDarkColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color.White,
    onPrimaryContainer = Color.Black,
    secondary = Color.White,
    onSecondary = Color.Black,
    secondaryContainer = Color.Black,
    onSecondaryContainer = Color.White,
    tertiary = Color.White,
    onTertiary = Color.Black,
    tertiaryContainer = Color.Black,
    onTertiaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceTint = Color.Transparent,
    surfaceVariant = Color.Black,
    onSurfaceVariant = Color.White,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color.Black,
    surfaceContainerHighest = Color.Black,
    outline = Color.White,
    outlineVariant = Color.White,
    inverseSurface = Color.White,
    inverseOnSurface = Color.Black,
    error = Color.White,
    onError = Color.Black,
    errorContainer = Color.Black,
    onErrorContainer = Color.White,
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

private val EInkTypography = Typography().let { base ->
    base.copy(
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Bold),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComicTagTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    eInkMode: Boolean = false,
    content: @Composable () -> Unit,
) {
    val appContext = LocalContext.current.applicationContext
    val targetScheme = remember(appContext, darkTheme, eInkMode) {
        when {
            eInkMode -> if (darkTheme) EInkDarkColors else EInkLightColors
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(appContext) else dynamicLightColorScheme(appContext)
            }
            darkTheme -> DarkColors
            else -> LightColors
        }
    }

    if (eInkMode) {
        MaterialTheme(
            colorScheme = if (darkTheme) EInkDarkColors else EInkLightColors,
            typography = EInkTypography,
        ) {
            CompositionLocalProvider(
                LocalEInkMode provides true,
                LocalIndication provides NoOpIndication,
                LocalRippleConfiguration provides null,
                content = content,
            )
        }
    } else {
        MaterialTheme(colorScheme = targetScheme.animated()) {
            CompositionLocalProvider(
                LocalEInkMode provides false,
                content = content,
            )
        }
    }
}
