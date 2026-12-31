package com.lopa.app.ui.parts

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lopa.app.ui.theme.Palette

/** A glass pill to pick one of a few words. The bright part slides to the picked one. */
@Composable
fun Segments(
  options: List<String>,
  picked: Int,
  onPick: (Int) -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = 48.dp,
  glass: GlassSource? = null,
) {
  BoxWithConstraints(modifier.height(height).glass(glass, height / 2).padding(5.dp)) {
    val width = maxWidth / options.size
    val offset by
      animateDpAsState(
        width * picked,
        spring(dampingRatio = .82f, stiffness = Spring.StiffnessMediumLow),
      )
    Box(
      Modifier.offset(x = offset)
        .width(width)
        .fillMaxHeight()
        .background(Palette.strong, CircleShape)
    )
    Row(Modifier.fillMaxSize()) {
      options.forEachIndexed { index, option ->
        val color by animateColorAsState(if (index == picked) Palette.onStrong else Palette.text)
        Box(
          Modifier.weight(1f)
            .fillMaxHeight()
            .clip(CircleShape)
            .selectable(index == picked, role = Role.RadioButton) { onPick(index) },
          Alignment.Center,
        ) {
          Text(option, color = color, maxLines = 1, style = MaterialTheme.typography.titleMedium)
        }
      }
    }
  }
}
