package com.lopa.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatHours
import com.lopa.app.format.formatRoundKm
import com.lopa.app.format.formatShortKm
import com.lopa.app.history.Week
import com.lopa.app.steps.WalkDay
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.kilo.Angles
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.anglesOf
import com.lopa.app.ui.kilo.drawKilo
import com.lopa.app.ui.kilo.goForward
import com.lopa.app.ui.kilo.lerp
import com.lopa.app.ui.kilo.reachDown
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.label
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import com.lopa.app.ui.tour.LocalTourPlaces
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** One lane of the track: how far it is done, and what it says below the track. */
internal class LaneText(val color: Color, val share: Float, val label: String, val value: String)

/** What the track shows. The first of the [lanes] is the outer one, which has no line below. */
internal class TrackText(
  val lanes: List<LaneText>,
  val value: String,
  val unit: String,
  val detail: String,
  val description: String,
  val flag: Boolean,
  /** Nobody has been out yet, so Kilo waits in the middle. */
  val waits: Boolean = false,
)

@Composable
internal fun weekTrack(
  week: Week,
  activity: ActivityType,
  training: Pair<Int, Int>?,
  waits: Boolean = false,
): TrackText {
  val other = if (activity == ActivityType.RUN) ActivityType.WALK else ActivityType.RUN
  val otherKm = week.now.distanceM(other).let { if (it > 0) formatShortKm(it) else "0" }
  val otherGoal = week.goalM(other)
  val timeGoal = week.goal.movingMs
  val km = week.now.distanceM(activity).let { if (it > 0) formatDistanceKm(it) else "0" }
  val goalM = week.goalM(activity)
  val flagM = week.flagM(activity)
  val fill = week.fill(activity)
  return TrackText(
    lanes =
      listOf(
        LaneText(activity.color, fill, stringResource(activity.label), km),
        LaneText(
          other.color,
          week.fill(other),
          stringResource(other.label),
          if (otherGoal == null) stringResource(R.string.kilometres, otherKm)
          else stringResource(R.string.km_of_goal, otherKm, formatRoundKm(otherGoal.toDouble())),
        ),
        LaneText(
          Palette.amber,
          week.timeFill,
          stringResource(R.string.time),
          if (timeGoal == null) hoursAndMinutes(week.now.movingMs)
          else
            stringResource(
              R.string.time_of_goal,
              week.now.movingMs.let { if (it > 0) formatHours(it) else "0" },
              formatHours(timeGoal),
            ),
        ),
        if (training == null) {
          LaneText(
            Palette.red,
            week.activeDays / 7f,
            stringResource(R.string.active_days),
            stringResource(R.string.days_of_seven, week.activeDays),
          )
        } else {
          LaneText(
            Palette.red,
            training.first.toFloat() / training.second,
            stringResource(R.string.training),
            stringResource(R.string.done_of, training.first, training.second),
          )
        },
      ),
    value = km,
    unit = stringResource(R.string.km),
    detail =
      when {
        goalM != null -> stringResource(R.string.from_goal_this_week, formatRoundKm(goalM.toDouble()))
        flagM == null -> stringResource(R.string.this_week_only)
        else -> stringResource(R.string.this_and_last_week, formatShortKm(flagM))
      },
    description =
      stringResource(
        if (goalM == null) R.string.week_done else R.string.week_done_of_goal,
        km,
        (100 * fill).toInt(),
      ),
    flag = flagM != null,
    waits = waits,
  )
}

@Composable
internal fun dayTrack(day: WalkDay): TrackText {
  val steps = formatCount(day.steps)
  val share = (day.steps.toFloat() / day.goal).coerceAtMost(1f)
  return TrackText(
    lanes =
      listOf(
        LaneText(Palette.walk, share, stringResource(R.string.steps), steps),
        LaneText(
          Palette.run,
          (day.distanceM / day.goalM).toFloat().coerceAtMost(1f),
          stringResource(R.string.distance),
          stringResource(
            R.string.km_of_goal,
            formatShortKm(day.distanceM),
            formatRoundKm(day.goalM),
          ),
        ),
        LaneText(
          Palette.amber,
          (day.activeMin / ACTIVE_MIN).coerceAtMost(1f),
          stringResource(R.string.active),
          stringResource(R.string.minutes, day.activeMin),
        ),
        LaneText(
          Palette.red,
          (day.streak / 7f).coerceAtMost(1f),
          stringResource(R.string.streak),
          stringResource(R.string.days_count, day.streak),
        ),
      ),
    value = steps,
    unit = stringResource(R.string.steps_unit),
    detail = stringResource(R.string.from_goal_today, formatCount(day.goal)),
    description =
      stringResource(R.string.steps_done_of_goal, steps, (100f * day.steps / day.goal).toInt()),
    flag = true,
  )
}

/** An hour on the move fills the lane. */
private const val ACTIVE_MIN = 60f

@Composable
private fun hoursAndMinutes(ms: Long): String {
  val minutes = (ms / 60_000).toInt()
  return if (minutes < 60) stringResource(R.string.minutes, minutes)
  else stringResource(R.string.hours_and_minutes, minutes / 60, minutes % 60)
}

/** A running track seen from above. Kilo is as far along the outer lane as you are. */
@Composable
internal fun TrackArcs(track: TrackText, activity: ActivityType, modifier: Modifier = Modifier) {
  val main = remember { Animatable(0f) }
  val stand = remember { Animatable(1f) }
  var backwards by remember { mutableStateOf(false) }
  val moves = motionAllowed()
  val fill = track.lanes[0].share
  LaunchedEffect(fill, moves) {
    if (!moves) {
      main.snapTo(fill)
    } else if (abs(fill - main.value) > .002f) {
      backwards = fill < main.value
      launch { stand.animateTo(0f, tween(140)) }
      main.animateTo(fill, tween(700 + (900 * abs(fill - main.value)).toInt(), easing = Arriving))
      backwards = false
      stand.animateTo(1f, tween(320))
    }
  }
  val fills =
    track.lanes.drop(1).mapIndexed { index, lane ->
      animateFloatAsState(lane.share, tween(900, 80 + 60 * index, Arriving))
    }
  val colors = track.lanes.map { animateColorAsState(it.color, tween(300)) }
  val flag = painterResource(R.drawable.ic_flag)
  val angles = remember { anglesOf() }
  // The tour has its own Kilo.
  val touring = LocalTourPlaces.current != null

  BoxWithConstraints(modifier.fillMaxWidth()) {
    val scale = maxWidth / DESIGN_WIDTH
    Box(
      Modifier.fillMaxWidth()
        .height(HEIGHT * scale)
        .clearAndSetSemantics { contentDescription = track.description }
        .drawBehind {
          scale(size.width / DESIGN_WIDTH.value, Offset.Zero) {
            lane(0, 1f, Palette.raised)
            (1..3).forEach { lane(it, 1f, Palette.surface) }
            lane(0, main.value, colors[0].value)
            fills.forEachIndexed { index, it -> lane(index + 1, it.value, colors[index + 1].value) }
            if (track.flag) flag(flag)
            if (!touring) kilo(angles, activity, main.value, stand.value, backwards, track.waits)
          }
        }
    )
    Column(
      Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).widthIn(max = 280.dp * scale),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row {
        Text(
          track.value,
          Modifier.alignByBaseline(),
          maxLines = 1,
          style = Numbers.large,
          color = Palette.text,
        )
        Text(
          track.unit,
          Modifier.alignByBaseline().padding(start = 6.dp),
          color = Palette.textSecond,
          maxLines = 1,
          style = MaterialTheme.typography.titleLarge,
        )
      }
      Text(
        track.detail,
        color = Palette.textSecond,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
      )
    }
  }
}

/** What the inner lanes are, below the track. */
@Composable
internal fun Legend(track: TrackText) {
  Row(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
    Arrangement.spacedBy(12.dp),
  ) {
    track.lanes.drop(1).forEach {
      Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Spacer(Modifier.size(8.dp).background(it.color, CircleShape))
          Text(it.label, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
        }
        Text(it.value, color = Palette.text, style = MaterialTheme.typography.titleMedium)
      }
    }
  }
}

// The track as drawn for a screen of this width. Angles start at the left and go over the top.
private val DESIGN_WIDTH = 412.dp
private val HEIGHT = 382.dp
private val centre = Offset(206f, 380f)
private val radii = floatArrayOf(239f, 213f, 187f, 161f)
private const val LANE = 22f
private const val FIRST_START = 34f
private const val FIRST_END = 140f
private const val OTHER_START = 2f
private const val OTHER_END = 178f

private fun DrawScope.lane(lane: Int, fill: Float, color: Color) {
  if (fill <= 0f) return
  val start = if (lane == 0) FIRST_START else OTHER_START
  val end = if (lane == 0) FIRST_END else OTHER_END
  val radius = radii[lane]
  drawArc(
    color,
    startAngle = 180f + start,
    sweepAngle = (end - start) * fill,
    useCenter = false,
    topLeft = centre - Offset(radius, radius),
    size = Size(radius * 2, radius * 2),
    style = Stroke(LANE),
  )
}

/** Planted upright at the end of the outer lane. */
private fun DrawScope.flag(flag: Painter) {
  val end = (180 - FIRST_END) * PI.toFloat() / 180f
  translate(centre.x + cos(end) * radii[0] - 12f, centre.y - sin(end) * radii[0] - 44f) {
    with(flag) { draw(Size(24f, 24f), colorFilter = ColorFilter.tint(Palette.text)) }
  }
}

private fun DrawScope.kilo(
  angles: Angles,
  activity: ActivityType,
  fill: Float,
  stand: Float,
  backwards: Boolean,
  waits: Boolean,
) {
  val run = if (activity == ActivityType.RUN) 1f else 0f
  val at = lerp(FIRST_START, FIRST_END, fill)
  val travelled = at * PI.toFloat() / 180f * radii[0]
  val moving = angles.goForward(travelled / lerp(80f, 150f, run), run)
  for (i in angles.indices) angles[i] = lerp(angles[i], KiloPose.STANDING.angles[i], stand)
  val height = lerp(moving, angles.reachDown(), stand)
  onTrack(if (waits) 90f else at.coerceAtLeast(LEFTMOST), radii[0] + LANE / 2) {
    scale(if (backwards) -KILO_SIZE else KILO_SIZE, KILO_SIZE, Offset.Zero) {
      translate(0f, -height) { drawKilo(angles) }
    }
  }
}

/** Draws with the origin on the track and up pointing away from the middle. */
private inline fun DrawScope.onTrack(
  degrees: Float,
  radius: Float,
  crossinline draw: DrawScope.() -> Unit,
) {
  translate(centre.x, centre.y) {
    rotate(degrees - 90f, Offset.Zero) { translate(0f, -radius) { draw() } }
  }
}

private const val KILO_SIZE = .6f

/** Further left Kilo would fall off the screen. */
private const val LEFTMOST = 64f
