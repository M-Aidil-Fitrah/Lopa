package com.lopa.app.ui.parts

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color

/** Text and icon for [ActivityType]. */
@get:StringRes
val ActivityType.label
  get() = if (this == ActivityType.RUN) R.string.run else R.string.walk

@get:DrawableRes
val ActivityType.icon
  get() = if (this == ActivityType.RUN) R.drawable.ic_run else R.drawable.ic_walk

@Composable
fun LopaIcon(@DrawableRes icon: Int, size: Dp = 24.dp, tint: Color = Palette.text) {
  Icon(painterResource(icon), contentDescription = null, Modifier.size(size), tint)
}

/** The big button of a screen. */
@Composable
fun BigButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  color: Color = Palette.run,
  enabled: Boolean = true,
  height: Dp = 64.dp,
  @DrawableRes icon: Int? = null,
  ink: Color = if (color == Palette.raised || color == Color.Transparent) Palette.text else Palette.onBright,
) {
  val shown = if (enabled) ink else Palette.textFaint
  Row(
    modifier
      .fillMaxWidth()
      .pressable(enabled, onClick, RoundedCornerShape(24.dp))
      .background(if (enabled) color else Palette.raised)
      .heightIn(min = height)
      .padding(horizontal = 20.dp, vertical = 12.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
  ) {
    if (icon != null) LopaIcon(icon, 20.dp, shown)
    Text(
      text,
      color = shown,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.titleLarge,
    )
  }
}

/** A quiet button that is only text. */
@Composable
fun TextLink(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  color: Color = Palette.textSecond,
) {
  Box(
    modifier
      .pressable(onClick = onClick, shape = RoundedCornerShape(12.dp))
      .heightIn(min = 48.dp)
      .padding(horizontal = 16.dp),
    Alignment.Center,
  ) {
    Text(text, color = color, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
  }
}

/** A round button with only an icon, so [description] says what it does. */
@Composable
fun RoundButton(
  @DrawableRes icon: Int,
  description: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  size: Dp = 48.dp,
  iconSize: Dp = 20.dp,
  tint: Color = Palette.text,
  glass: GlassSource? = null,
) {
  Box(
    modifier.size(size).glass(glass, size / 2).pressable(onClick = onClick, shape = CircleShape),
    Alignment.Center,
  ) {
    Icon(painterResource(icon), description, Modifier.size(iconSize), tint)
  }
}

/** Running or walking. The coloured part slides to the picked one. */
@Composable
fun ActivitySwitch(
  picked: ActivityType,
  onPick: (ActivityType) -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = 48.dp,
  radius: Dp = 24.dp,
) {
  BoxWithConstraints(
    modifier
      .height(height)
      .clip(RoundedCornerShape(radius))
      .background(Palette.surface)
      .border(1.dp, Palette.lane.copy(alpha = .7f), RoundedCornerShape(radius))
      .padding(4.dp)
  ) {
    val half = maxWidth / 2
    val offset by animateDpAsState(if (picked == ActivityType.RUN) 0.dp else half)
    val color by animateColorAsState(picked.color)
    Box(
      Modifier.offset(x = offset)
        .width(half)
        .fillMaxHeight()
        .background(color, RoundedCornerShape(radius - 4.dp))
    )
    Row(Modifier.fillMaxSize()) {
      ActivityType.entries.forEach { activity ->
        val tint by
          animateColorAsState(if (activity == picked) Palette.onBright else Palette.textSecond)
        Row(
          Modifier.weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(radius - 4.dp))
            .selectable(activity == picked, role = Role.RadioButton) { onPick(activity) },
          Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
          Alignment.CenterVertically,
        ) {
          LopaIcon(activity.icon, 20.dp, tint)
          Text(
            stringResource(activity.label),
            color = tint,
            maxLines = 1,
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }
    }
  }
}

/** Only the look of a switch: the row around it takes the tap. */
@Composable
fun Toggle(on: Boolean, color: Color = Palette.run) {
  val track by animateColorAsState(if (on) color else Palette.raised)
  val knob by animateColorAsState(if (on) Palette.onBright else Palette.textFaint)
  val offset by animateDpAsState(if (on) 24.dp else 4.dp)
  Box(Modifier.size(48.dp, 28.dp).background(track, CircleShape), Alignment.CenterStart) {
    Box(Modifier.offset(x = offset).size(20.dp).background(knob, CircleShape))
  }
}

/** Shrinks a little under the finger. */
@Composable
fun Modifier.pressable(
  enabled: Boolean = true,
  onClick: () -> Unit,
  shape: Shape = RoundedCornerShape(24.dp),
): Modifier {
  val touches = remember { MutableInteractionSource() }
  val pressed by touches.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) .97f else 1f)
  return graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
    .clip(shape)
    .clickable(touches, indication = null, enabled, role = Role.Button, onClick = onClick)
}
