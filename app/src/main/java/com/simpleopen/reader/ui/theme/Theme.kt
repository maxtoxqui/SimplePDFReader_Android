package com.simpleopen.reader.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LightEditorialColorScheme = lightColorScheme(
    primary = SlateNavyPrimary,
    onPrimary = OnSlateNavy,
    primaryContainer = SlateNavyContainer,
    onPrimaryContainer = OnSlateNavyContainer,
    secondary = AntiqueBronzeAccent,
    onSecondary = OnAntiqueBronze,
    secondaryContainer = AntiqueBronzeContainer,
    onSecondaryContainer = OnAntiqueBronzeContainer,
    tertiary = AntiqueBronzeAccent,
    onTertiary = OnAntiqueBronze,
    tertiaryContainer = AntiqueBronzeContainer,
    onTertiaryContainer = OnAntiqueBronzeContainer,
    background = AlabasterBackground,
    onBackground = DeepCharcoalInk,
    surface = WarmPaperSurface,
    onSurface = DeepCharcoalInk,
    surfaceVariant = WarmPaperSurface,
    onSurfaceVariant = SecondaryWarmInk,
    surfaceContainerLowest = AlabasterBackground,
    surfaceContainerLow = WarmPaperSurface,
    surfaceContainer = WarmPaperSurface,
    surfaceContainerHigh = WarmSurfaceContainerHigh,
    surfaceContainerHighest = WarmSurfaceContainerHigh,
    outline = OutlineWarmLight,
    outlineVariant = SubtleHairlineLight,
    error = EditorialErrorLight
)

val DarkEditorialColorScheme = darkColorScheme(
    primary = MutedSlatePrimary,
    onPrimary = OnMutedSlate,
    primaryContainer = MutedSlateContainer,
    onPrimaryContainer = OnMutedSlateContainer,
    secondary = MutedBrassAccent,
    onSecondary = OnMutedBrass,
    secondaryContainer = MutedBrassContainer,
    onSecondaryContainer = OnMutedBrassContainer,
    tertiary = MutedBrassAccent,
    onTertiary = OnMutedBrass,
    tertiaryContainer = MutedBrassContainer,
    onTertiaryContainer = OnMutedBrassContainer,
    background = ObsidianBackground,
    onBackground = SoftParchmentInk,
    surface = ObsidianSurface,
    onSurface = SoftParchmentInk,
    surfaceVariant = ObsidianSurface,
    onSurfaceVariant = MutedParchmentInk,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHigh,
    outline = OutlineWarmDark,
    outlineVariant = SubtleHairlineDark,
    error = EditorialErrorDark
)

@Composable
fun SimplePdfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkEditorialColorScheme else LightEditorialColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SimplePdfTypography,
        content = content
    )
}
