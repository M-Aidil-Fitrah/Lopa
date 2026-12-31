package com.lopa.app.ui.training

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlinx.coroutines.delay

/** A screen with something to set up, and the button to go on always in sight below. */
@Composable
internal fun SetUp(
  title: String,
  action: String,
  onAction: () -> Unit,
  onBack: () -> Unit,
  enabled: Boolean = true,
  color: Color = Palette.run,
  content: @Composable ColumnScope.() -> Unit,
) {
  BackHandler(onBack = onBack)
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding()) {
    ScreenTitle(R.drawable.ic_back, stringResource(R.string.back), title, onBack)
    Column(
      Modifier.weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      Arrangement.spacedBy(16.dp),
      content = content,
    )
    BigButton(
      action,
      onAction,
      Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
      color,
      enabled,
      height = 72.dp,
    )
  }
}

@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(vertical = 4.dp),
    content = content,
  )
}

/** What a row sets, a line about it, and a stepper with its [value]. */
@Composable
internal fun StepperRow(
  title: String,
  detail: String,
  value: String,
  onLess: (() -> Unit)?,
  onMore: (() -> Unit)?,
) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(start = 20.dp, end = 12.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, color = Palette.text, style = MaterialTheme.typography.titleMedium)
      Text(detail, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
    }
    Stepper(title, value, onLess, onMore)
  }
}

/** Less and more, with [value] between them. Null for a side that has come to its end. */
@Composable
internal fun Stepper(
  description: String,
  value: String,
  onLess: (() -> Unit)?,
  onMore: (() -> Unit)?,
) {
  Row(
    Modifier.width(156.dp).height(48.dp).background(Palette.raised, CircleShape),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Step(R.drawable.ic_remove, stringResource(R.string.less_of, description), onLess)
    Text(
      value,
      Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
      color = Palette.text,
      textAlign = TextAlign.Center,
      maxLines = 1,
      softWrap = false,
      style = Numbers.small,
    )
    Step(R.drawable.ic_add, stringResource(R.string.more_of, description), onMore)
  }
}

/** Goes on by itself while the finger stays on it. */
@Composable
private fun Step(@DrawableRes icon: Int, description: String, onStep: (() -> Unit)?) {
  val touches = remember { MutableInteractionSource() }
  val pressed by touches.collectIsPressedAsState()
  val step by rememberUpdatedState(onStep)
  var held by remember { mutableStateOf(false) }
  LaunchedEffect(pressed) {
    if (!pressed) return@LaunchedEffect
    held = false
    delay(HOLD_MS)
    held = true
    while (true) {
      step?.invoke()
      delay(REPEAT_MS)
    }
  }
  Box(
    Modifier.size(48.dp)
      .clip(CircleShape)
      .clickable(
        touches,
        indication = null,
        enabled = onStep != null,
        role = Role.Button,
        onClick = { if (!held) step?.invoke() },
      ),
    Alignment.Center,
  ) {
    Icon(
      painterResource(icon),
      description,
      Modifier.size(20.dp),
      if (onStep != null) Palette.accent else Palette.lane,
    )
  }
}

private const val HOLD_MS = 420L
private const val REPEAT_MS = 90L

/** One of a few answers in a list, with something at its [end]. */
@Composable
internal fun ChoiceRow(
  picked: Boolean,
  title: String,
  detail: String,
  onPick: () -> Unit,
  end: @Composable () -> Unit,
) {
  Row(
    Modifier.fillMaxWidth()
      .selectable(picked, role = Role.RadioButton, onClick = onPick)
      .heightIn(min = 64.dp)
      .padding(start = 20.dp, end = 16.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically,
  ) {
    val ring by animateColorAsState(if (picked) Palette.accent else Palette.lane)
    val dot by animateDpAsState(if (picked) 7.dp else 1.dp)
    Spacer(Modifier.size(22.dp).border(if (picked) dot else 2.dp, ring, CircleShape))
    Column(Modifier.weight(1f)) {
      Text(title, color = Palette.text, style = MaterialTheme.typography.titleMedium)
      Text(detail, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
    }
    end()
  }
}
