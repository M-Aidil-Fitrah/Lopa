package com.lopa.app.ui.training

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.LapKind
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatShortKm
import com.lopa.app.training.Intervals
import com.lopa.app.training.Part
import com.lopa.app.training.toJson
import com.lopa.app.training.workoutOf
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlin.math.abs

/** How a session of intervals is put together, drawn as it will be run. */
@Composable
fun IntervalSetup(start: Intervals, onStart: (Intervals) -> Unit, onBack: () -> Unit) {
  var plan by rememberSaveable(start, stateSaver = saver) { mutableStateOf(start) }
  SetUp(
    stringResource(R.string.set_up_intervals),
    stringResource(R.string.start_intervals),
    { onStart(plan) },
    onBack,
  ) {
    Structure(plan)
    SettingsCard {
      val easy = stringResource(R.string.easy_run)
      Slow(R.string.warm_up, easy, plan.warmUpM) { plan = plan.copy(warmUpM = it) }
      StepperRow(
        stringResource(R.string.repeats),
        stringResource(R.string.repeats_detail),
        stringResource(R.string.times, plan.repeats),
        step(plan.repeats, -1, 1..30) { plan = plan.copy(repeats = it) },
        step(plan.repeats, 1, 1..30) { plan = plan.copy(repeats = it) },
      )
      StepperRow(
        stringResource(R.string.repeat_length),
        stringResource(R.string.repeat_length_detail),
        stringResource(R.string.metres, plan.repeatM),
        lengths.lastOrNull { it < plan.repeatM }?.let { { plan = plan.copy(repeatM = it) } },
        lengths.firstOrNull { it > plan.repeatM }?.let { { plan = plan.copy(repeatM = it) } },
      )
      StepperRow(
        stringResource(R.string.target_pace),
        stringResource(R.string.each_repeat, formatDuration(plan.repeatMs)),
        formatPace(plan.paceSecPerKm),
        step(plan.paceSecPerKm, -5, PACES) { plan = plan.copy(paceSecPerKm = it) },
        step(plan.paceSecPerKm, 5, PACES) { plan = plan.copy(paceSecPerKm = it) },
      )
      StepperRow(
        stringResource(R.string.rest),
        stringResource(R.string.rest_detail),
        if (plan.restSec == 0) stringResource(R.string.no_goal) else formatDuration(plan.restSec * 1_000L),
        step(plan.restSec, -15, 0..600) { plan = plan.copy(restSec = it) },
        step(plan.restSec, 15, 0..600) { plan = plan.copy(restSec = it) },
      )
      Slow(R.string.cool_down, easy, plan.coolDownM) { plan = plan.copy(coolDownM = it) }
    }
  }
}

@Composable
private fun Slow(@StringRes title: Int, detail: String, meters: Int, onChange: (Int) -> Unit) {
  StepperRow(
    stringResource(title),
    detail,
    if (meters == 0) stringResource(R.string.no_goal)
    else stringResource(R.string.kilometres, formatShortKm(meters.toDouble())),
    step(meters, -500, 0..5_000, onChange),
    step(meters, 500, 0..5_000, onChange),
  )
}

/** Moves [value] to the next multiple of [by], or null at the end of [range]. */
internal fun step(value: Int, by: Int, range: IntRange, onChange: (Int) -> Unit): (() -> Unit)? {
  val size = abs(by)
  val next = if (by > 0) Math.floorDiv(value, size) * size + size else (value - 1).floorDiv(size) * size
  val to = next.coerceIn(range)
  return if (to == value) null else ({ onChange(to) })
}

internal val PACES = 150..900

private val lengths = listOf(100, 200, 300, 400, 500, 600, 800, 1_000, 1_200, 1_600, 2_000, 3_000, 5_000)

/** Every part as a block: high for fast, low for slow, and a dot for a rest. */
@Composable
private fun Structure(plan: Intervals) {
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(top = 16.dp, bottom = 20.dp),
    Arrangement.spacedBy(16.dp),
  ) {
    Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
      Text(
        stringResource(R.string.kilometres, formatDistanceKm(plan.distanceM.toDouble())),
        Modifier.alignByBaseline(),
        color = Palette.text,
        style = Numbers.small,
      )
      Text(
        stringResource(R.string.about_minutes, plan.estimateMinutes),
        Modifier.alignByBaseline(),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyLarge,
      )
    }
    val parts = plan.parts
    Spacer(
      Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(104.dp).drawBehind { blocks(parts) }
    )
  }
}

private fun DrawScope.blocks(parts: List<Part>) {
  fun width(part: Part) =
    when (part.kind) {
      LapKind.REPEAT -> 26f
      LapKind.REST -> 14f
      else -> 48f
    }
  val whole = parts.sumOf { width(it).toDouble() }.toFloat() + GAP * (parts.size - 1)
  val scale = (size.width / whole.dp.toPx()).coerceAtMost(1.4f)
  var x = (size.width - whole.dp.toPx() * scale) / 2
  parts.forEach { part ->
    val block = width(part).dp.toPx() * scale
    val (height, color) =
      when (part.kind) {
        LapKind.REPEAT -> 104.dp to Palette.run
        LapKind.REST -> 28.dp to Palette.lane
        else -> 44.dp to Palette.slow
      }
    val high = height.toPx()
    drawRoundRect(
      color,
      Offset(x, size.height - high),
      Size(block, high),
      CornerRadius(minOf(8.dp.toPx(), block / 2)),
    )
    x += block + GAP.dp.toPx() * scale
  }
}

private const val GAP = 3.4f

private val saver = Saver<Intervals, String>({ it.toJson() }, { workoutOf(it) as Intervals })

@Preview(name = "atur interval", widthDp = 412, heightDp = 915)
@Composable
private fun IntervalSetupPreview() = LopaTheme { IntervalSetup(Intervals(), {}, {}) }
