package com.lopa.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import com.lopa.app.data.ActivityType

private val colors =
  darkColorScheme(
    primary = Palette.run,
    onPrimary = Palette.onBright,
    primaryContainer = Palette.run,
    onPrimaryContainer = Palette.onBright,
    secondary = Palette.walk,
    onSecondary = Palette.onBright,
    tertiary = Palette.amber,
    onTertiary = Palette.onBright,
    background = Palette.ground,
    onBackground = Palette.text,
    surface = Palette.ground,
    onSurface = Palette.text,
    surfaceVariant = Palette.surface,
    onSurfaceVariant = Palette.textSecond,
    surfaceContainerLowest = Palette.deep,
    surfaceContainerLow = Palette.surface,
    surfaceContainer = Palette.surface,
    surfaceContainerHigh = Palette.surface,
    surfaceContainerHighest = Palette.raised,
    outline = Palette.lane,
    outlineVariant = Palette.raised,
    error = Palette.red,
    onError = Palette.onBright,
  )

@Composable
fun LopaTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

/** Orange belongs to running and sky blue to walking, everywhere. */
val ActivityType.color
  get() = if (this == ActivityType.RUN) Palette.run else Palette.walk
