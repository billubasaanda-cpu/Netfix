package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val NetfixAmoledColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = AmoledBlack,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = NeonEmerald,
    onSecondary = AmoledBlack,
    secondaryContainer = NeonEmeraldContainer,
    onSecondaryContainer = NeonEmerald,
    tertiary = LowSky,
    onTertiary = AmoledBlack,
    tertiaryContainer = LowSkyContainer,
    onTertiaryContainer = LowSky,
    background = AmoledBlack,
    onBackground = IceWhite,
    surface = ObsidianSurface,
    onSurface = IceWhite,
    surfaceVariant = DeepGraphite,
    onSurfaceVariant = MutedSteel,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = DeepGraphite,
    surfaceContainerHighest = DeepGraphite.copy(alpha = 0.95f),
    outline = TacticalOutline,
    outlineVariant = TacticalOutlineBright,
    error = CriticalCrimson,
    onError = IceWhite,
    errorContainer = CriticalCrimsonContainer,
    onErrorContainer = CriticalCrimson,
)

val NetfixShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun NetfixTheme(
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = NetfixAmoledColorScheme,
        typography = NetfixTypography,
        shapes = NetfixShapes,
        content = content,
    )
}
