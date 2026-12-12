package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

data class NexusSemanticColors(
    val healthy: Color,
    val healthyContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val critical: Color,
    val criticalContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val isDark: Boolean,
)

private val DarkSemanticColors = NexusSemanticColors(
    healthy = StatusHealthyDark,
    healthyContainer = StatusHealthyContainerDark,
    warning = StatusWarningDark,
    warningContainer = StatusWarningContainerDark,
    critical = StatusCriticalDark,
    criticalContainer = StatusCriticalContainerDark,
    neutral = StatusNeutralDark,
    neutralContainer = StatusNeutralContainerDark,
    hairline = DarkHairline,
    hairlineStrong = DarkHairlineStrong,
    isDark = true,
)

private val LightSemanticColors = NexusSemanticColors(
    healthy = StatusHealthyLight,
    healthyContainer = StatusHealthyContainerLight,
    warning = StatusWarningLight,
    warningContainer = StatusWarningContainerLight,
    critical = StatusCriticalLight,
    criticalContainer = StatusCriticalContainerLight,
    neutral = StatusNeutralLight,
    neutralContainer = StatusNeutralContainerLight,
    hairline = LightHairline,
    hairlineStrong = LightHairlineStrong,
    isDark = false,
)

val LocalNexusColors = staticCompositionLocalOf { DarkSemanticColors }

private val NexusPureBlackColorScheme = darkColorScheme(
    primary = SystemAccentDark,
    onPrimary = PureBlack,
    primaryContainer = ElevatedCharcoal,
    onPrimaryContainer = InkDarkPrimary,
    secondary = InkDarkSecondary,
    onSecondary = PureBlack,
    secondaryContainer = ElevatedCharcoal,
    onSecondaryContainer = InkDarkPrimary,
    tertiary = StatusHealthyDark,
    onTertiary = PureBlack,
    tertiaryContainer = StatusHealthyContainerDark,
    onTertiaryContainer = StatusHealthyDark,
    background = PureBlack,
    onBackground = InkDarkPrimary,
    surface = PureBlack,
    onSurface = InkDarkPrimary,
    surfaceVariant = ElevatedCharcoal,
    onSurfaceVariant = InkDarkSecondary,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = GraphiteCard,
    surfaceContainerHigh = ElevatedCharcoal,
    surfaceContainerHighest = Color(0xFF222226),
    outline = DarkHairline,
    outlineVariant = DarkHairlineStrong,
    error = StatusCriticalDark,
    onError = PureWhiteCard,
    errorContainer = StatusCriticalContainerDark,
    onErrorContainer = StatusCriticalDark,
)

private val NexusOffWhiteColorScheme = lightColorScheme(
    primary = SystemAccentLight,
    onPrimary = PureWhiteCard,
    primaryContainer = LightMutedSurface,
    onPrimaryContainer = InkLightPrimary,
    secondary = InkLightSecondary,
    onSecondary = PureWhiteCard,
    secondaryContainer = LightMutedSurface,
    onSecondaryContainer = InkLightPrimary,
    tertiary = StatusHealthyLight,
    onTertiary = PureWhiteCard,
    tertiaryContainer = StatusHealthyContainerLight,
    onTertiaryContainer = StatusHealthyLight,
    background = SoftOffWhite,
    onBackground = InkLightPrimary,
    surface = SoftOffWhite,
    onSurface = InkLightPrimary,
    surfaceVariant = LightMutedSurface,
    onSurfaceVariant = InkLightSecondary,
    surfaceContainerLowest = PureWhiteCard,
    surfaceContainerLow = SoftOffWhite,
    surfaceContainer = PureWhiteCard,
    surfaceContainerHigh = LightMutedSurface,
    surfaceContainerHighest = Color(0xFFE7E6E0),
    outline = LightHairline,
    outlineVariant = LightHairlineStrong,
    error = StatusCriticalLight,
    onError = PureWhiteCard,
    errorContainer = StatusCriticalContainerLight,
    onErrorContainer = StatusCriticalLight,
)

val NexusShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun NexusTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val colorScheme = if (darkTheme) NexusPureBlackColorScheme else NexusOffWhiteColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalNexusColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NexusTypography,
            shapes = NexusShapes,
            content = content,
        )
    }
}
