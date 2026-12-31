package com.lopa.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.lopa.app.data.ActivityType

/** The Material parts use the colours of the app as well. */
private fun materialColors(light: Boolean): ColorScheme {
  val base = if (light) lightColorScheme() else darkColorScheme()
  return base.copy(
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
    surfaceContainerLowest = Palette.surface,
    surfaceContainerLow = Palette.surface,
    surfaceContainer = Palette.surface,
    surfaceContainerHigh = Palette.surface,
    surfaceContainerHighest = Palette.raised,
    outline = Palette.lane,
    outlineVariant = Palette.raised,
    error = Palette.red,
    onError = Palette.onBright,
  )
}

/** The whole app, dark unless [light]. */
@Composable
fun LopaTheme(light: Boolean = false, content: @Composable () -> Unit) {
  // Before anything below reads a colour, so nothing is drawn twice.
  if (Palette.isLight != light) Palette.isLight = light
  MaterialTheme(remember(light) { materialColors(light) }, typography = typography, content = content)
}

/** Orange belongs to running and sky blue to walking, everywhere. */
val ActivityType.color
  get() = if (this == ActivityType.RUN) Palette.run else Palette.walk
