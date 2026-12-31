package com.lopa.app.ui.parts

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.lopa.app.ui.theme.Palette

/** Content that scrolls up fades out before it reaches the clock. Lies over the top of a screen. */
@Composable
fun TopShade(strength: DrawScope.() -> Float = { 1f }) {
  val clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  Spacer(
    Modifier.fillMaxWidth().height(clock + 8.dp).drawBehind {
      drawRect(shade, alpha = strength())
    }
  )
}

private val shade
  get() =
    Brush.verticalGradient(
      0f to Palette.ground,
      .62f to Palette.ground.copy(alpha = .94f),
      1f to Palette.ground.copy(alpha = 0f),
    )
