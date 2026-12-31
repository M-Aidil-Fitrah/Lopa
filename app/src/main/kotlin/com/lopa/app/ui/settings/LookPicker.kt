package com.lopa.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.settings.Look
import com.lopa.app.ui.theme.Colors
import com.lopa.app.ui.theme.DarkColors
import com.lopa.app.ui.theme.LightColors
import com.lopa.app.ui.theme.Palette

/** Dark, light, or whatever the phone does, each with a small home screen. */
@Composable
internal fun LookPicker(look: Look, onLook: (Look) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      stringResource(R.string.look),
      Modifier.semantics { heading() },
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(10.dp)) {
      Look.entries.forEach { Sample(it, it == look, Modifier.weight(1f)) { onLook(it) } }
    }
  }
}

@get:StringRes
private val Look.label
  get() =
    when (this) {
      Look.DARK -> R.string.look_dark
      Look.LIGHT -> R.string.look_light
      Look.PHONE -> R.string.look_phone
    }

@Composable
private fun Sample(look: Look, picked: Boolean, modifier: Modifier, onPick: () -> Unit) {
  val shape = RoundedCornerShape(20.dp)
  val ring by animateColorAsState(if (picked) Palette.accent else Palette.hairline)
  Column(
    modifier.clip(shape).selectable(picked, role = Role.RadioButton, onClick = onPick),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterHorizontally,
  ) {
    Spacer(
      Modifier.fillMaxWidth()
        .height(116.dp)
        .clip(shape)
        .drawBehind {
          when (look) {
            Look.DARK -> home(DarkColors)
            Look.LIGHT -> home(LightColors)
            Look.PHONE -> {
              clipRect(right = size.width / 2) { home(DarkColors) }
              clipRect(left = size.width / 2) { home(LightColors) }
            }
          }
        }
        .border(if (picked) 3.dp else 1.dp, ring, shape)
    )
    Text(
      stringResource(look.label),
      color = if (picked) Palette.text else Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

/** The figure and the arcs of the home screen. */
private fun DrawScope.home(colors: Colors) {
  drawRect(colors.ground)
  val s = 1.dp.toPx()
  drawRoundRect(colors.text, Offset(14 * s, 16 * s), Size(44 * s, 14 * s), CornerRadius(5 * s))
  drawRoundRect(colors.textSecond, Offset(14 * s, 36 * s), Size(64 * s, 6 * s), CornerRadius(3 * s))
  val middle = Offset(size.width / 2, 124 * s)
  listOf(colors.amber to 62, Palette.run to 44, colors.red to 26).forEach { (color, radius) ->
    drawCircle(color, radius * s, middle, style = Stroke(15 * s))
  }
}
