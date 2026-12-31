package com.lopa.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatRoundKm
import com.lopa.app.format.formatShortKm
import com.lopa.app.history.Week
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.kilo.Angles
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.anglesOf
import com.lopa.app.ui.kilo.drawKilo
import com.lopa.app.ui.kilo.goForward
import com.lopa.app.ui.kilo.lerp
import com.lopa.app.ui.kilo.reachDown
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/** This week as a running track seen from above. Kilo is as far along the outer lane as you are. */
@Composable
fun WeekArcs(
  week: Week,
  activity: ActivityType,
  training: Pair<Int, Int>? = null,
  modifier: Modifier = Modifier,
) {
  val other = if (activity == ActivityType.RUN) ActivityType.WALK else ActivityType.RUN
  val main = remember { Animatable(0f) }
  val stand = remember { Animatable(1f) }
  var backwards by remember { mutableStateOf(false) }
  val moves = motionAllowed()
  val fill = week.fill(activity)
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
  val secondFill by animateFloatAsState(week.fill(other), tween(900, 80, Arriving))
  val timeFill by animateFloatAsState(week.timeFill, tween(900, 140, Arriving))
  val daysShare = training?.let { it.first.toFloat() / it.second } ?: (week.activeDays / 7f)
  val daysFill by animateFloatAsState(daysShare, tween(900, 200, Arriving))
  val mainColor by animateColorAsState(activity.color, tween(300))
  val otherColor by animateColorAsState(other.color, tween(300))
  val flag = painterResource(R.drawable.ic_flag)
  val showFlag = week.flagM(activity) != null
  val angles = remember { anglesOf() }

  BoxWithConstraints(modifier.fillMaxWidth()) {
    val scale = maxWidth / DESIGN_WIDTH
    val km = formatDistanceKm(week.now.distanceM(activity))
    val goalM = week.goalM(activity)
    val label =
      stringResource(
        if (goalM == null) R.string.week_done else R.string.week_done_of_goal,
        km,
        (100 * fill).toInt(),
      )
    Box(
      Modifier.fillMaxWidth()
        .height(HEIGHT * scale)
        .clearAndSetSemantics { contentDescription = label }
        .drawBehind {
          scale(size.width / DESIGN_WIDTH.value, Offset.Zero) {
            lane(0, 1f, Palette.raised)
            (1..3).forEach { lane(it, 1f, Palette.surface) }
            lane(0, main.value, mainColor)
            lane(1, secondFill, otherColor)
            lane(2, timeFill, Palette.amber)
            lane(3, daysFill, Palette.red)
            if (showFlag) flag(flag)
            kilo(angles, activity, main.value, stand.value, backwards)
          }
        }
    )
    Column(
      Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).widthIn(max = 280.dp * scale),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row {
        Text(
          km,
          Modifier.alignByBaseline(),
          maxLines = 1,
          style = Numbers.large,
          color = Palette.text,
        )
        Text(
          stringResource(R.string.km),
          Modifier.alignByBaseline().padding(start = 6.dp),
          color = Palette.textSecond,
          style = MaterialTheme.typography.titleLarge,
        )
      }
      val last = week.flagM(activity)
      Text(
        when {
          goalM != null -> stringResource(R.string.from_goal_this_week, formatRoundKm(goalM.toDouble()))
          last == null -> stringResource(R.string.this_week_only)
          else -> stringResource(R.string.this_and_last_week, formatShortKm(last))
        },
        color = Palette.textSecond,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
      )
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
) {
  val run = if (activity == ActivityType.RUN) 1f else 0f
  val at = lerp(FIRST_START, FIRST_END, fill)
  val travelled = at * PI.toFloat() / 180f * radii[0]
  val moving = angles.goForward(travelled / lerp(80f, 150f, run), run)
  for (i in angles.indices) angles[i] = lerp(angles[i], KiloPose.STANDING.angles[i], stand)
  val height = lerp(moving, angles.reachDown(), stand)
  onTrack(at.coerceAtLeast(LEFTMOST), radii[0] + LANE / 2) {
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
