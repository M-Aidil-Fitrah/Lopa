package com.lopa.app.ui.record

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Lap
import com.lopa.app.data.LapKind
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.record.RunState
import com.lopa.app.training.Intervals
import com.lopa.app.training.LapTracker
import com.lopa.app.training.Part
import com.lopa.app.ui.kilo.MovingKilo
import com.lopa.app.ui.parts.HugeFigure
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filter

/** What the oval and the boxes need besides the huge digits. */
private val REST = 420.dp

/** One part of the intervals: a lap around the track, with Kilo on it. */
@Composable
internal fun IntervalFace(
  run: RunState,
  workout: Intervals,
  middle: @Composable () -> Unit,
  bottom: @Composable () -> Unit,
) {
  val part = run.lap.part ?: return
  val resting = part.kind == LapKind.REST
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    TopRow(run, middle = middle, icon = R.drawable.ic_interval, label = R.string.interval)
    BoxWithConstraints(Modifier.weight(1f)) {
      val height = maxHeight
      val roomy = height >= 500.dp
      val oval = if (roomy) OVAL else 156.dp
      val others = if (roomy) REST else REST - (OVAL - oval) - 84.dp
      Column(Modifier.padding(horizontal = 20.dp)) {
        Heading(titleOf(part, workout), detailOf(part, run, workout))
        HugeFigure(
          if (resting) formatDuration(roundUp(run.lap.leftMs)) else formatPace(run.lap.paceSecPerKm),
          Modifier.padding(top = Tall.gap).height((height - others).coerceIn(72.dp, Tall.digits)),
        )
        Track(run, workout, part, Modifier.padding(top = 56.dp).height(oval))
        if (roomy) Repeats(run, workout, Modifier.padding(top = 24.dp))
      }
    }
    bottom()
  }
}

private val OVAL = 212.dp

/** A countdown shows its last second until it is over. */
private fun roundUp(ms: Long?): Long = ((ms ?: 0) + 999) / 1_000 * 1_000

@Composable
private fun titleOf(part: Part, workout: Intervals): String =
  when (part.kind) {
    LapKind.WARM_UP -> stringResource(R.string.warm_up)
    LapKind.REST -> stringResource(R.string.rest)
    LapKind.COOL_DOWN -> stringResource(R.string.cool_down)
    else -> stringResource(R.string.repeat_of, part.repeat, workout.repeats)
  }

@Composable
private fun detailOf(part: Part, run: RunState, workout: Intervals): String =
  when (part.kind) {
    LapKind.REPEAT -> stringResource(R.string.target_is, formatPace(workout.paceSecPerKm))
    LapKind.REST -> stringResource(R.string.then_repeat, doneRepeats(run).size + 1)
    else -> stringResource(R.string.easy)
  }

private fun doneRepeats(run: RunState): List<Lap> = run.laps.filter { it.kind == LapKind.REPEAT }

/** A running track seen from above. It fills from the finish line, and Kilo runs at the front. */
@Composable
private fun Track(run: RunState, workout: Intervals, part: Part, modifier: Modifier) {
  val color =
    when (part.kind) {
      LapKind.REPEAT -> Palette.run
      LapKind.REST -> Palette.amber
      else -> Palette.slow
    }
  // Every part starts at the line again, without running back to it.
  key(run.lap.number) {
    val fill by animateFloatAsState(run.lap.fill, tween(900, easing = LinearEasing))
    BoxWithConstraints(modifier.fillMaxWidth()) {
      val density = LocalDensity.current
      val small = maxHeight < OVAL
      val size = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }
      val lane = with(density) { LANE.toPx() }
      val way = remember(size) { PathMeasure().apply { setPath(oval(size, lane), false) } }
      Spacer(
        Modifier.fillMaxSize().drawBehind {
          drawPath(oval(size, lane), Palette.raised, style = Stroke(lane))
          val done = Path()
          way.getSegment(0f, way.length * fill, done)
          if (fill > 0f) drawPath(done, color, style = Stroke(lane))
          drawPath(oval(size, lane), Palette.ground, style = Stroke(2.dp.toPx()))
        }
      )
      Column(
        Modifier.align(Alignment.Center).padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        val leftM = run.lap.leftM
        if (leftM == null) {
          Text(
            stringResource(R.string.repeat_number, doneRepeats(run).size + 1),
            color = Palette.text,
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            stringResource(R.string.metres, workout.repeatM),
            color = Palette.text,
            style = Numbers.medium,
          )
          Text(
            stringResource(R.string.target_is, formatPace(workout.paceSecPerKm)),
            color = Palette.textSecond,
            style = MaterialTheme.typography.bodyMedium,
          )
        } else {
          Row {
            Text(
              ceil(leftM).toInt().toString(),
              Modifier.alignByBaseline(),
              color = Palette.text,
              style = if (small) Numbers.medium else Numbers.large,
            )
            Text(
              stringResource(R.string.metre),
              Modifier.alignByBaseline().padding(start = 4.dp),
              color = Palette.textSecond,
              style = MaterialTheme.typography.titleLarge,
            )
          }
          Text(
            next(part, run, workout),
            color = Palette.textSecond,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
      val at = way.getPosition(way.length * fill.coerceIn(0f, .9999f))
      val ahead = way.getTangent(way.length * fill.coerceIn(0f, .9999f)).x >= -.05f
      val side = with(density) { KILO.toPx() }
      // Smaller on the lower side, where it would cover the words in the middle.
      val scale = if (at.y > size.height / 2) .68f else 1f
      val shownScale by animateFloatAsState(scale, tween(500))
      MovingKilo(
        if (part.kind == LapKind.REST) ActivityType.WALK else ActivityType.RUN,
        Modifier.offset { IntOffset((at.x - side / 2).roundToInt(), (at.y - side * .96f).roundToInt()) }
          .size(KILO)
          .graphicsLayer {
            scaleX = if (ahead) shownScale else -shownScale
            scaleY = shownScale
            transformOrigin = TransformOrigin(.5f, 1f)
          },
      )
    }
  }
}

private val LANE = 30.dp
private val KILO = 80.dp

/** From the middle of the lower side, first to the left, as races are run seen from inside. */
private fun oval(size: Size, lane: Float): Path {
  val inset = lane / 2
  val bend = size.height - lane
  return Path().apply {
    moveTo(size.width / 2, size.height - inset)
    lineTo(inset + bend / 2, size.height - inset)
    arcTo(Rect(inset, inset, inset + bend, inset + bend), 90f, 180f, false)
    lineTo(size.width - inset - bend / 2, inset)
    arcTo(Rect(size.width - inset - bend, inset, size.width - inset, inset + bend), 270f, 180f, false)
    lineTo(size.width / 2, size.height - inset)
  }
}

@Composable
private fun next(part: Part, run: RunState, workout: Intervals): String {
  val parts = workout.parts
  val next = parts.getOrNull(run.laps.size + 1)
  return when (next?.kind) {
    LapKind.REST -> stringResource(R.string.left_then_rest, formatDuration(next.ms ?: 0))
    LapKind.REPEAT -> stringResource(R.string.left_then_repeat, next.repeat)
    LapKind.COOL_DOWN -> stringResource(R.string.left_then_cool_down)
    else -> stringResource(R.string.left_then_done)
  }
}

/** Every repeat as a box: its time, the one that goes on, and those still to come. */
@Composable
private fun Repeats(run: RunState, workout: Intervals, modifier: Modifier) {
  val done = doneRepeats(run)
  val current = run.lap.part?.takeIf { it.kind == LapKind.REPEAT }?.repeat
  val boxes: @Composable (Int, Modifier) -> Unit = { repeat, box ->
    RepeatBox(repeat, done.getOrNull(repeat - 1), repeat == current, box)
  }
  if (workout.repeats <= 6) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
      for (repeat in 1..workout.repeats) boxes(repeat, Modifier.weight(1f))
      // Two or three repeats do not become wide slabs.
      repeat(4 - workout.repeats) { Spacer(Modifier.weight(1f)) }
    }
  } else {
    val list = rememberLazyListState((done.size - 2).coerceAtLeast(0))
    LaunchedEffect(done.size) { list.animateScrollToItem((done.size - 2).coerceAtLeast(0)) }
    LazyRow(modifier.fillMaxWidth(), list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(workout.repeats) { boxes(it + 1, Modifier.width(56.dp)) }
    }
  }
}

@Composable
private fun RepeatBox(repeat: Int, lap: Lap?, current: Boolean, modifier: Modifier) {
  val back by animateColorAsState(if (current) Palette.run else Palette.surface)
  val color = if (current) Palette.onBright else if (lap != null) Palette.text else Palette.textFaint
  Column(
    modifier.height(72.dp)
      .background(back, RoundedCornerShape(18.dp))
      .semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
  ) {
    Text("$repeat", color = color, style = MaterialTheme.typography.bodyMedium)
    if (lap != null) {
      Text(
        formatDuration(lap.movingMs),
        color = color,
        maxLines = 1,
        style = MaterialTheme.typography.titleMedium,
      )
    } else {
      LopaIcon(if (current) R.drawable.ic_run else R.drawable.ic_interval, 20.dp, if (current) color else Palette.lane)
    }
  }
}

private fun preview(laps: List<Lap>, meters: Double, ms: Long): RunState {
  val workout = Intervals()
  val tracker = LapTracker(workout.parts, laps)
  val distanceM = laps.sumOf { it.distanceM } + meters
  val movingMs = laps.sumOf { it.movingMs } + ms
  return previewRun.copy(
    distanceM = distanceM,
    movingMs = movingMs,
    workout = workout,
    laps = laps,
    lap = tracker.current(distanceM, movingMs),
  )
}

private val previewLaps =
  listOf(
    Lap(LapKind.WARM_UP, 1_000.0, 355_000),
    Lap(LapKind.REPEAT, 400.0, 115_000),
    Lap(LapKind.REST, 90.0, 90_000),
    Lap(LapKind.REPEAT, 400.0, 117_000),
    Lap(LapKind.REST, 90.0, 90_000),
  )

@Preview(name = "interval", widthDp = 412, heightDp = 915)
@Composable
private fun IntervalPreview() = LopaTheme {
  RunningScreen(preview(previewLaps, 220.0, 63_000), emptyList(), previewPoint, true)
}

@Preview(name = "interval istirahat", widthDp = 412, heightDp = 915)
@Composable
private fun RestPreview() = LopaTheme {
  RunningScreen(preview(previewLaps.take(4), 60.0, 52_000), emptyList(), previewPoint, true)
}

@Preview(name = "interval awal", widthDp = 375, heightDp = 794)
@Composable
private fun WarmUpPartPreview() = LopaTheme {
  RunningScreen(preview(emptyList(), 80.0, 30_000), emptyList(), previewPoint, true)
}

@Preview(name = "interval pendek", widthDp = 360, heightDp = 640)
@Composable
private fun ShortIntervalPreview() = LopaTheme {
  RunningScreen(preview(previewLaps, 350.0, 99_000), emptyList(), previewPoint, true)
}
