package com.lopa.app.ui.record

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Split
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.format.stepsPerMinute
import com.lopa.app.record.GpsSignal
import com.lopa.app.record.RunState
import com.lopa.app.record.energyKcal
import com.lopa.app.record.secondsFaster
import com.lopa.app.ui.parts.FigureRow
import com.lopa.app.ui.parts.FigureText
import com.lopa.app.ui.parts.GlassSource
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.Segments
import com.lopa.app.ui.parts.glass
import com.lopa.app.ui.parts.icon
import com.lopa.app.ui.parts.label
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** What is recorded on the left, the GPS on the right, and [middle] between them. */
@Composable
internal fun TopRow(
  run: RunState,
  color: Color = Palette.text,
  gps: Color = Palette.accent,
  @DrawableRes icon: Int = run.activity.icon,
  @StringRes label: Int = run.activity.label,
  middle: @Composable () -> Unit = {},
) {
  Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).height(56.dp)) {
    Row(
      Modifier.align(Alignment.CenterStart),
      Arrangement.spacedBy(8.dp),
      Alignment.CenterVertically,
    ) {
      LopaIcon(icon, 22.dp, color)
      Text(
        stringResource(label),
        color = color,
        style = MaterialTheme.typography.titleMedium,
      )
    }
    Box(Modifier.align(Alignment.Center)) { middle() }
    Row(
      Modifier.align(Alignment.CenterEnd),
      Arrangement.spacedBy(6.dp),
      Alignment.CenterVertically,
    ) {
      val accuracy = run.accuracyM
      LopaIcon(R.drawable.ic_gps, 18.dp, gps)
      Text(
        when {
          run.signal == GpsSignal.SEARCHING || accuracy == null -> stringResource(R.string.gps_wait)
          run.signal == GpsSignal.LOST -> stringResource(R.string.gps_lost)
          else -> stringResource(R.string.metres, accuracy.toInt().coerceAtMost(999))
        },
        color = color,
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

@Composable
internal fun NumbersOrMap(map: Boolean, glass: GlassSource? = null, onPick: (Boolean) -> Unit) {
  Segments(
    listOf(stringResource(R.string.numbers), stringResource(R.string.map)),
    if (map) 1 else 0,
    { onPick(it == 1) },
    Modifier.size(148.dp, 48.dp),
    glass = glass,
  )
}

@Composable
internal fun LockedPill() {
  Row(
    Modifier.height(48.dp).background(Palette.surface, CircleShape).padding(horizontal = 16.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(R.drawable.ic_lock, 20.dp, Palette.accent)
    Text(
      stringResource(R.string.locked),
      color = Palette.text,
      style = MaterialTheme.typography.titleMedium,
    )
  }
}

/** Finished kilometres, the latest on top, each compared with the one before it. */
@Composable
internal fun SplitRow(split: Split, splits: List<Split>) {
  Row(
    Modifier.fillMaxWidth().height(46.dp).semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      stringResource(R.string.km_number, split.km),
      Modifier.weight(.8f),
      color = Palette.textSecond,
      maxLines = 1,
      style = MaterialTheme.typography.bodyLarge,
    )
    Text(
      formatPace(paceSecPerKm(1000.0, split.movingMs)),
      Modifier.weight(1f),
      color = Palette.text,
      maxLines = 1,
      style = Numbers.small,
    )
    Text(
      faster(secondsFaster(splits, split.km)),
      Modifier.weight(2f).padding(start = 8.dp),
      color = Palette.textSecond,
      maxLines = 1,
      textAlign = TextAlign.End,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}

@Composable
private fun faster(seconds: Int?): String =
  when {
    seconds == null -> ""
    seconds > 0 -> stringResource(R.string.seconds_faster, seconds)
    seconds < 0 -> stringResource(R.string.seconds_slower, abs(seconds))
    else -> stringResource(R.string.just_as_fast)
  }

/** The last kilometre of a walk, the way up, and what it took. */
@Composable
internal fun WalkFacts(run: RunState, weightKg: Int?, modifier: Modifier = Modifier) {
  val km = run.splits.lastOrNull()
  val energy = weightKg?.let { energyKcal(run.activity, run.distanceM, it) }
  if (km == null && run.climb.hills == 0 && energy == null) return
  Column(
    modifier
      .fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 6.dp)
  ) {
    if (km != null) {
      WalkFact(
        stringResource(R.string.km_number, km.km),
        formatPace(paceSecPerKm(1000.0, km.movingMs)),
        km.steps?.let { stringResource(R.string.steps_value, formatCount(it)) },
      )
    }
    if (run.climb.hills > 0) {
      WalkFact(
        stringResource(R.string.up),
        stringResource(R.string.metres, run.climb.meters),
        stringResource(R.string.hills_count, run.climb.hills),
      )
    }
    if (energy != null) {
      WalkFact(stringResource(R.string.energy), stringResource(R.string.kcal, energy), null)
    }
  }
}

@Composable
private fun WalkFact(label: String, value: String, detail: String?) {
  Row(
    Modifier.fillMaxWidth().height(46.dp).semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      label,
      Modifier.width(60.dp),
      color = Palette.textSecond,
      maxLines = 1,
      style = MaterialTheme.typography.bodyLarge,
    )
    Text(value, Modifier.weight(1f), color = Palette.text, maxLines = 1, style = Numbers.small)
    if (detail != null) {
      Text(
        detail,
        color = Palette.textSecond,
        maxLines = 1,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

/** The lock, the big pause button, and the voice. */
@Composable
internal fun Controls(
  voice: Boolean,
  onLock: () -> Unit,
  onPause: () -> Unit,
  onVoice: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  glass: GlassSource? = null,
) {
  Row(
    modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(start = 44.dp, end = 44.dp, top = 12.dp, bottom = 24.dp),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
  ) {
    RoundButton(
      R.drawable.ic_lock,
      stringResource(R.string.lock_screen),
      onLock,
      size = 56.dp,
      iconSize = 22.dp,
      glass = glass,
    )
    Box(
      Modifier.size(96.dp)
        .background(Palette.strong, CircleShape)
        .pressable(onClick = onPause, shape = CircleShape),
      Alignment.Center,
    ) {
      Icon(
        painterResource(R.drawable.ic_pause_large),
        stringResource(R.string.pause),
        Modifier.size(44.dp),
        Palette.onStrong,
      )
    }
    RoundButton(
      if (voice) R.drawable.ic_sound else R.drawable.ic_sound_off,
      stringResource(if (voice) R.string.voice_off else R.string.voice_on),
      { onVoice(!voice) },
      size = 56.dp,
      iconSize = 22.dp,
      glass = glass,
    )
  }
}

/** A knob that must be dragged all the way, so rain or a pocket cannot press anything. */
@Composable
internal fun SlideToUnlock(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
  val scope = rememberCoroutineScope()
  val haptics = LocalHapticFeedback.current
  val moved = remember { Animatable(0f) }
  val action = stringResource(R.string.unlock)
  BoxWithConstraints(
    modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp)
      .height(80.dp)
      .background(Palette.surface, CircleShape)
      .padding(8.dp)
      .semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = action
        onClick(action) {
          onUnlock()
          true
        }
      }
  ) {
    val end = with(LocalDensity.current) { (maxWidth - 64.dp).toPx() }
    Text(
      stringResource(R.string.slide_to_unlock),
      Modifier.align(Alignment.Center).padding(start = 48.dp).graphicsLayer {
        alpha = 1f - (moved.value / end * 1.6f).coerceIn(0f, 1f)
      },
      color = Palette.textSecond,
      style = MaterialTheme.typography.titleMedium,
    )
    Box(
      Modifier.offset { IntOffset(moved.value.roundToInt(), 0) }
        .size(64.dp)
        .background(Palette.strong, CircleShape)
        .draggable(
          rememberDraggableState { delta ->
            scope.launch { moved.snapTo((moved.value + delta).coerceIn(0f, end)) }
          },
          Orientation.Horizontal,
          onDragStopped = {
            if (moved.value > end * .85f) {
              haptics.performHapticFeedback(HapticFeedbackType.Confirm)
              onUnlock()
            } else {
              moved.animateTo(0f)
            }
          },
        ),
      Alignment.Center,
    ) {
      LopaIcon(R.drawable.ic_lock, 24.dp, Palette.onStrong)
    }
  }
}

/** Explains where the distance comes from while the GPS is weak. */
@Composable
internal fun WeakSignal(modifier: Modifier = Modifier, glass: GlassSource? = null) {
  Row(
    modifier.fillMaxWidth().glass(glass, 24.dp).padding(16.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(R.drawable.ic_gps, 24.dp, Palette.accent)
    Column {
      Text(
        stringResource(R.string.gps_weak),
        color = Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        stringResource(R.string.distance_from_steps),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

/** Distance, time, and how fast: pace for a run, steps a minute for a walk. */
@Composable
internal fun ThreeFigures(
  run: RunState,
  modifier: Modifier = Modifier,
  color: Color = Palette.text,
  quiet: Color = Palette.textSecond,
) {
  val distance =
    FigureText(
      stringResource(R.string.distance),
      formatDistanceKm(run.distanceM),
      stringResource(R.string.km),
    )
  val time = FigureText(stringResource(R.string.time), formatDuration(run.movingMs))
  val speed =
    if (run.activity == ActivityType.RUN) {
      FigureText(
        stringResource(R.string.average),
        formatPace(run.avgPaceSecPerKm),
        stringResource(R.string.per_km),
      )
    } else {
      FigureText(
        stringResource(R.string.cadence),
        stepsPerMinute(run.steps, run.movingMs)?.toString() ?: "--",
        stringResource(R.string.per_minute),
      )
    }
  FigureRow(listOf(distance, time, speed), modifier, color, quiet)
}

/** The heights of the screens with one huge figure. */
internal object Tall {
  /** The digits as designed. */
  val digits = 163.dp

  /** The space between the heading and the digits. */
  val gap = 20.dp
}
