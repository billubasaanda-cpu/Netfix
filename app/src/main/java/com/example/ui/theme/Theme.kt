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

private val NexusAmoledColorScheme = darkColorScheme(
    primary = ElectricBlueBright,
    onPrimary = AmoledBlack,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = ElectricBlueBright,
    secondary = NexusPurpleSoft,
    onSecondary = AmoledBlack,
    secondaryContainer = NexusPurpleContainer,
    onSecondaryContainer = NexusPurpleSoft,
    tertiary = NeonEmerald,
    onTertiary = AmoledBlack,
    tertiaryContainer = NeonEmeraldContainer,
    onTertiaryContainer = NeonEmerald,
    background = AmoledBlack,
    onBackground = IceWhite,
    surface = DeepNavy,
    onSurface = IceWhite,
    surfaceVariant = DeepGraphite,
    onSurfaceVariant = MutedSteel,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = DeepNavy,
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

val NexusShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun NexusTheme(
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
        colorScheme = NexusAmoledColorScheme,
        typography = NetfixTypography,
        shapes = NexusShapes,
        content = content,
    )
}

@Composable
fun NetfixTheme(
    content: @Composable () -> Unit,
) = NexusTheme(content)
