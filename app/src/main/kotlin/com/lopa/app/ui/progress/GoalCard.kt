package com.lopa.app.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPartOfMonth
import com.lopa.app.format.formatRoundKm
import com.lopa.app.progress.GoalProgress
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.progressOf
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.anglesOf
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** "5 km" */
@Composable
fun nameOf(distance: RaceDistance): String =
  stringResource(R.string.kilometres, formatRoundKm(distance.meters))

/** "5 km di bawah 25:00" */
@Composable
fun nameOf(goal: TimeGoal): String =
  stringResource(R.string.goal_under, nameOf(goal.distance), formatDuration(goal.movingMs))

/** The road from the first time over the distance to the goal, with Kilo where the record is. */
@Composable
fun GoalCard(progress: GoalProgress, today: LocalDate, zone: ZoneId, onOpen: () -> Unit) {
  val left = progress.leftMs
  Column(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.surface)
      .clickable(role = Role.Button, onClick = onOpen)
      .padding(20.dp)
  ) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
      Text(
        nameOf(progress.goal),
        Modifier.weight(1f),
        color = Palette.text,
        style = MaterialTheme.typography.titleLarge,
      )
      LopaIcon(R.drawable.ic_chevron, 20.dp, Palette.textSecond)
    }
    Text(
      when {
        left == null -> stringResource(R.string.goal_never, nameOf(progress.goal.distance))
        progress.reached -> stringResource(R.string.goal_reached)
        else -> stringResource(R.string.goal_left, formatDuration(left))
      },
      Modifier.padding(top = 4.dp, bottom = 4.dp),
      color = if (progress.reached) Palette.accentText else Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
    Road(progress, today, zone)
  }
}

@Composable
private fun Road(progress: GoalProgress, today: LocalDate, zone: ZoneId) {
  val share = progress.share.coerceIn(0f, 1f)
  var reached by rememberSaveable { mutableFloatStateOf(0f) }
  val at = remember { Animatable(reached) }
  val moves = motionAllowed()
  LaunchedEffect(share, moves) {
    if (moves) at.animateTo(share, tween(1_200, 200, Arriving)) else at.snapTo(share)
    reached = share
  }
  val flag = painterResource(R.drawable.ic_flag)
  val angles = remember { anglesOf() }
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val scale = maxWidth / ROAD_WIDTH
    Spacer(
      Modifier.fillMaxWidth()
        .height(ROAD_HEIGHT * scale)
        .drawBehind {
          scale(size.width / ROAD_WIDTH.value, Offset.Zero) {
            drawPath(road, Palette.raised, style = wide)
            val length = PathMeasure().apply { setPath(road, false) }
            val done = Path()
            length.getSegment(0f, length.length * at.value, done)
            if (at.value > 0f) drawPath(done, Palette.run, style = wide)
            drawPath(road, Palette.ground, style = middle)
            translate(312f, 4f) {
              with(flag) { draw(Size(24f, 24f), colorFilter = ColorFilter.tint(Palette.accent)) }
            }
            val here = length.getPosition(length.length * at.value.coerceAtMost(CLOSEST))
            val pose = if (progress.reached) KiloPose.CHEERING else KiloPose.STANDING
            kilo(angles, here, running = at.isRunning, side = KILO, pose = pose)
          }
        }
    )
    val first = progress.first
    val record = progress.record
    // Kilo stands over the first part of the road until a third of the way.
    val early = share < .35f
    if (first != null && record != null) {
      if (first.recordingId != record.recordingId) {
        Milestone(first.movingMs, whenOf(first, today, zone), 0.dp, if (early) 36.dp else 102.dp, scale)
      }
      val now = stringResource(R.string.record_now)
      if (early) Milestone(record.movingMs, now, 112.dp, 176.dp, scale)
      else Milestone(record.movingMs, now, 268.dp, 176.dp, scale, toLeft = true)
    }
    val goalEnd = if (share > .72f) 226.dp else 296.dp
    val word = stringResource(R.string.goal_word)
    Milestone(progress.goal.movingMs, word, goalEnd, 12.dp, scale, toLeft = true)
  }
}

private fun whenOf(effort: Effort, today: LocalDate, zone: ZoneId) =
  formatPartOfMonth(Instant.ofEpochMilli(effort.startedAtMs).atZone(zone).toLocalDate(), today)

/** A time with [label] under it, to the right of [x], or [toLeft] of it. */
@Composable
private fun BoxScope.Milestone(
  ms: Long,
  label: String,
  x: Dp,
  y: Dp,
  scale: Float,
  toLeft: Boolean = false,
) {
  val place =
    if (toLeft) Modifier.align(Alignment.TopEnd).offset((x - ROAD_WIDTH) * scale, y * scale)
    else Modifier.offset(x * scale, y * scale)
  Column(
    place.semantics(mergeDescendants = true) {},
    horizontalAlignment = if (toLeft) Alignment.End else Alignment.Start,
  ) {
    Text(formatDuration(ms), color = Palette.text, maxLines = 1, style = Numbers.small)
    Text(label, color = Palette.textSecond, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
  }
}

// The road as drawn for a card of this size.
private val ROAD_WIDTH = 332.dp
private val ROAD_HEIGHT = 232.dp
private const val KILO = 91f

/** Further along the road Kilo would stand in front of the flag. */
private const val CLOSEST = .84f

private val wide = Stroke(28f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val middle = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))

private val road: Path =
  listOf(
      14 to 196, 47 to 190, 72 to 176, 92 to 157, 112 to 138, 135 to 124, 164 to 118, 199 to 123,
      222 to 133, 238 to 145, 254 to 152, 276 to 150, 296 to 137, 306 to 116, 309 to 91, 311 to 67,
      318 to 48,
    )
    .map { (x, y) -> Offset(x.toFloat(), y.toFloat()) }
    .let { points ->
      Path().apply {
        moveTo(points[0].x, points[0].y)
        for (i in 1..points.lastIndex) {
          val from = points[i - 1]
          val to = points[i]
          val before = points[(i - 2).coerceAtLeast(0)]
          val after = points[(i + 1).coerceAtMost(points.lastIndex)]
          val leaving = from + (to - before) / 6f
          val arriving = to - (after - from) / 6f
          cubicTo(leaving.x, leaving.y, arriving.x, arriving.y, to.x, to.y)
        }
      }
    }

@Preview(name = "jalan ke target", widthDp = 412, heightDp = 1440)
@Composable
private fun GoalCardsPreview() = LopaTheme {
  val today = LocalDate.of(2026, 12, 30)
  val zone = ZoneId.systemDefault()
  fun run(day: LocalDate, ms: Long) =
    Effort("$day", RaceDistance.FIVE_KM, ms, day.atTime(6, 0).atZone(zone).toInstant().toEpochMilli())
  val first = run(LocalDate.of(2026, 10, 4), 1_690_000)
  Column(Modifier.background(Palette.ground).padding(20.dp), Arrangement.spacedBy(12.dp)) {
    listOf(1_665_000L, 1_590_000, 1_515_000, 1_490_000).forEach {
      val goal = TimeGoal(RaceDistance.FIVE_KM, 1_500_000)
      GoalCard(progressOf(goal, listOf(first, run(today, it))), today, zone) {}
    }
  }
}
