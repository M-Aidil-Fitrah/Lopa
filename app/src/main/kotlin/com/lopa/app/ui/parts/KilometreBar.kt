package com.lopa.app.ui.parts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lopa.app.ui.theme.Palette

/** A stretch of running track that fills up. [lanes] draws the lines between its lanes. */
@Composable
fun KilometreBar(
  fill: Float,
  color: Color,
  modifier: Modifier = Modifier,
  height: Dp = 40.dp,
  lanes: Int = 3,
) {
  val shown by animateFloatAsState(fill.coerceIn(0f, 1f), tween(600))
  Spacer(
    modifier
      .fillMaxWidth()
      .height(height)
      .clip(RoundedCornerShape(height * .36f))
      .background(Palette.raised)
      .drawBehind {
        drawRect(color, size = Size(size.width * shown, size.height))
        for (line in 1 until lanes) {
          val y = size.height * line / lanes
          drawLine(Palette.ground, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
        }
      }
  )
}
