package com.lopa.app.ui.record

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.HugeFigure
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import kotlinx.coroutines.delay

/** Three seconds to put the phone away. A tap goes back. */
@Composable
internal fun CountdownScreen(
  activity: ActivityType,
  onCancel: () -> Unit = {},
  onDone: () -> Unit = {},
) {
  var left by remember { mutableIntStateOf(3) }
  var started by remember { mutableStateOf(false) }
  val done by rememberUpdatedState(onDone)
  fun start() {
    if (!started) {
      started = true
      done()
    }
  }
  LaunchedEffect(Unit) {
    while (left > 0) {
      delay(1_000)
      left--
    }
    start()
  }
  // Locking the phone right after the tap must not lose the run. It has to start before the app
  // leaves the screen, because Android does not allow it afterwards.
  LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { start() }
  BackHandler(onBack = onCancel)

  val background = if (activity == ActivityType.RUN) Palette.red else Palette.walk
  val moves = motionAllowed()
  val size = remember { Animatable(1f) }
  LaunchedEffect(left) {
    if (!moves) return@LaunchedEffect
    size.snapTo(1.25f)
    size.animateTo(1f, spring(dampingRatio = .55f, stiffness = Spring.StiffnessMediumLow))
  }
  Column(
    Modifier.fillMaxSize()
      .background(background)
      .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onCancel)
      .safeDrawingPadding(),
    Arrangement.SpaceBetween,
    Alignment.CenterHorizontally,
  ) {
    Text(
      stringResource(R.string.tap_to_cancel),
      Modifier.padding(top = 24.dp),
      color = Palette.onBright,
      style = MaterialTheme.typography.titleMedium,
    )
    HugeFigure(
      left.coerceAtLeast(1).toString(),
      Modifier.weight(1f).padding(vertical = 24.dp).graphicsLayer {
        scaleX = size.value
        scaleY = size.value
      },
      Palette.onBright,
      biggest = 620.dp,
      centred = true,
    )
    Kilo(KiloPose.READY, Modifier.size(232.dp).offset(y = (-8).dp))
  }
}

@Preview(name = "hitung mundur", widthDp = 412, heightDp = 915)
@Composable
private fun CountdownPreview() = LopaTheme { CountdownScreen(ActivityType.RUN) }
