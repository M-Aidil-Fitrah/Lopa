package com.lopa.app.ui.record

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.record.RunState
import com.lopa.app.record.latestIsFastest
import com.lopa.app.training.Chase
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.HugeFigure
import com.lopa.app.ui.theme.DarkColors
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch

/** A finished kilometre fills the screen for a moment. A tap ends it. */
@Composable
internal fun KilometreScreen(run: RunState, onEnd: () -> Unit, bottom: @Composable () -> Unit) {
  val split = run.splits.lastOrNull() ?: return
  val chase = (run.workout as? Chase)?.takeIf { it.distanceM == split.km * 1_000 }
  val chaseMs = chase?.finishMs(run.splits)
  val moves = motionAllowed()
  val jump = remember { Animatable(if (moves) 0f else 1f) }
  val burst = remember { Animatable(if (moves) 0f else .5f) }
  LaunchedEffect(Unit) {
    if (!moves) return@LaunchedEffect
    launch { burst.animateTo(1f, tween(2_400, easing = LinearEasing)) }
    jump.animateTo(1f, spring(dampingRatio = .5f, stiffness = Spring.StiffnessLow))
  }
  val ground = run.activity.color
  Column(
    Modifier.fillMaxSize()
      .background(ground)
      .drawBehind { bend(ground) }
      .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onEnd)
  ) {
    TopRow(run, color = Palette.onBright, gps = Palette.onBright)
    Column(Modifier.padding(horizontal = 20.dp)) {
      Heading(
        stringResource(if (chase == null) R.string.km_done else R.string.chase_done, split.km),
        when {
          chase != null && chaseMs != null -> resultOf(chase, chaseMs)
          latestIsFastest(run.splits) -> stringResource(R.string.fastest_so_far)
          else -> null
        },
        color = Palette.onBright,
        quiet = Palette.onBright,
      )
      HugeFigure(
        if (chaseMs != null) formatDuration(chaseMs)
        else formatPace(paceSecPerKm(1000.0, split.movingMs)),
        Modifier.padding(top = Tall.gap).height(Tall.digits),
        Palette.onBright,
      )
      ThreeFigures(
        run,
        Modifier.padding(top = 16.dp),
        color = Palette.onBright,
        quiet = Palette.onBright,
      )
    }
    Box(
      Modifier.fillMaxWidth().weight(1f).drawBehind { party(jump.value, burst.value) },
      Alignment.Center,
    ) {
      Kilo(
        KiloPose.RUNNING,
        Modifier.sizeIn(maxWidth = 276.dp).aspectRatio(1f, matchHeightConstraintsFirst = true).graphicsLayer {
          rotationZ = -8f
          translationY = (1f - jump.value) * size.height * .4f
          scaleX = .7f + .3f * jump.value
          scaleY = scaleX
        },
      )
    }
    bottom()
  }
}

/** Who was first, and by how much. */
@Composable
internal fun resultOf(chase: Chase, runnerMs: Long): String {
  val ahead = chase.distanceM / 1_000 * chase.paceSecPerKm - (runnerMs / 1_000).toInt()
  return when {
    ahead > 0 -> stringResource(R.string.chase_won, formatDuration(ahead * 1_000L))
    ahead < 0 -> stringResource(R.string.chase_lost, formatDuration(-ahead * 1_000L))
    else -> stringResource(R.string.chase_even)
  }
}

/** The bend of the track along the bottom of the screen. */
private fun DrawScope.bend(ground: Color) {
  val scale = size.width / 412.dp.toPx()
  val lane = 44.dp.toPx() * scale
  val middle = Offset(size.width / 2, size.height + 210.dp.toPx() * scale)
  repeat(5) {
    drawCircle(
      lerp(ground, Palette.deep, .55f + .1f * it),
      460.dp.toPx() * scale - it * (lane + 5.dp.toPx() * scale),
      middle,
      style = Stroke(lane),
    )
  }
}

/** The dark disc behind Kilo, its rays, and confetti that falls once. */
private fun DrawScope.party(jump: Float, burst: Float) {
  val radius = minOf(size.height * .42f, 122.dp.toPx())
  drawCircle(Palette.deep, radius * jump.coerceAtLeast(0f), center)
  val rays = 14
  for (i in 0 until rays) {
    val angle = 2 * PI.toFloat() * i / rays
    val way = Offset(sin(angle), -cos(angle))
    val from = radius + 14.dp.toPx()
    val to = from + 34.dp.toPx() * jump.coerceIn(0f, 1.2f)
    drawLine(
      if (i % 2 == 0) Palette.cream else Palette.deep,
      center + way * from,
      center + way * to,
      5.dp.toPx(),
      StrokeCap.Round,
    )
  }
  if (burst >= 1f) return
  confetti.forEach { piece ->
    val fly = 1f - (1f - burst) * (1f - burst)
    val x = center.x + piece.x * size.width * .56f * fly
    val y = center.y - piece.up * size.height * .5f * fly + size.height * .9f * burst * burst
    rotate(piece.turn * burst * 360, Offset(x, y)) {
      drawRoundRect(
        piece.color,
        Offset(x - 4.dp.toPx(), y - 7.dp.toPx()),
        Size(8.dp.toPx(), 14.dp.toPx()),
        CornerRadius(2.dp.toPx()),
      )
    }
  }
}

private class Confetti(
  val x: Float,
  val up: Float,
  val turn: Float,
  val color: Color,
)

private val confetti =
  Random(4).let { random ->
    val colors = listOf(Palette.cream, DarkColors.red, DarkColors.amber, Palette.walk)
    List(36) {
      Confetti(
        x = random.nextFloat() * 2 - 1,
        up = random.nextFloat() * 1.2f - .1f,
        turn = random.nextFloat() * 4 - 2,
        color = colors[it % colors.size],
      )
    }
  }
