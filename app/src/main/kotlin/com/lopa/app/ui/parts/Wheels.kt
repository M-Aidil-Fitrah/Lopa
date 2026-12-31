package com.lopa.app.ui.parts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lopa.app.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * One wheel: what it turns, and which of its [values] is under the lens. A wheel that [loops] goes
 * on with its first value after the last.
 */
class Wheel(
  val description: String,
  val values: List<String>,
  val position: Int,
  val loops: Boolean = false,
  val onTurn: (Int) -> Unit,
) {
  /** The value on row [row], counted from the first. */
  fun at(row: Int): Int =
    if (loops) row.mod(values.size) else row.coerceIn(values.indices)
}

/**
 * Wheels to turn with a finger, next to each other under one glass lens. [style] is how large a
 * value is under the lens, and [between] stands between two wheels.
 */
@Composable
fun Wheels(
  wheels: List<Wheel>,
  style: TextStyle,
  modifier: Modifier = Modifier,
  between: String? = null,
  height: Dp = 332.dp,
  lens: Dp = 112.dp,
) {
  val glass = rememberGlassSource()
  val measurer = rememberTextMeasurer(cacheSize = 32)
  val turning = wheels.mapIndexed { index, wheel -> rememberTurning(index, wheel) }
  val row = with(LocalDensity.current) { (height / ROWS).toPx() }
  val widths =
    remember(measurer, style, wheels.map { it.values }) {
      wheels.map { wheel -> measurer.measure("0".repeat(wheel.values.maxOf { it.length }), style).size.width }
    }
  Box(modifier.fillMaxWidth().height(height), Alignment.Center) {
    // The values above and below lie behind the glass, and the one under it on top.
    Spacer(
      Modifier.fillMaxSize().behindGlass(glass).drawBehind {
        drawRect(Palette.ground)
        turning.forEachIndexed { index, it ->
          // A single digit stands against what follows it.
          val room = if (between != null && index < wheels.lastIndex) widths[index].toFloat() else 0f
          val x = middleOf(index, widths)
          turn(it.value, row, measurer, wheels[index], style, x, room, Palette.textFaint) { far ->
            (1f - far * .33f).coerceIn(0f, .72f)
          }
        }
      }
    )
    Spacer(Modifier.fillMaxWidth().height(lens).glass(glass, lens / 2))
    Spacer(
      Modifier.fillMaxWidth().height(lens).clipToBounds().drawBehind {
        turning.forEachIndexed { index, it ->
          val room = if (between != null && index < wheels.lastIndex) widths[index].toFloat() else 0f
          val x = middleOf(index, widths)
          turn(it.value, row, measurer, wheels[index], style, x, room, Palette.text) { far ->
            (1f - far * 1.6f).coerceIn(0f, 1f)
          }
        }
        if (between != null) {
          for (index in 1..wheels.lastIndex) {
            val end = middleOf(index - 1, widths) + widths[index - 1] / 2f
            val start = middleOf(index, widths) - widths[index] / 2f
            val x = (end + start) / 2
            value(measurer.measure(between, style), x, size.height / 2, 1f, Palette.text, 1f, 0f)
          }
        }
      }
    )
    Row(Modifier.fillMaxSize()) {
      wheels.forEachIndexed { index, wheel -> Grip(wheel, turning[index], row, Modifier.weight(1f)) }
    }
  }
}

private const val ROWS = 5

/** What three wheels leave free on both sides, where the lens is round. */
val WHEELS_INSET = 12.dp

/** Two wheels stand close together, as one time. */
private fun DrawScope.middleOf(index: Int, widths: List<Int>): Float {
  if (widths.size == 2) {
    val gap = widths.max() * .38f
    val left = (size.width - widths.sum() - gap) / 2
    return if (index == 0) left + widths[0] / 2f else left + widths[0] + gap + widths[1] / 2f
  }
  val inset = WHEELS_INSET.toPx()
  return inset + (size.width - 2 * inset) * (index + .5f) / widths.size
}

@Composable
private fun rememberTurning(index: Int, wheel: Wheel): Animatable<Float, *> {
  val at = remember(index, wheel.values) { Animatable(wheel.position.toFloat()) }
  val onTurn by rememberUpdatedState(wheel.onTurn)
  val haptics = LocalHapticFeedback.current
  LaunchedEffect(at) {
    snapshotFlow { wheel.at(at.value.roundToInt()) }
      .drop(1)
      .collect {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        onTurn(it)
      }
  }
  return at
}

/** Takes the finger for one wheel, and says its value to a screen reader. */
@Composable
private fun Grip(wheel: Wheel, at: Animatable<Float, *>, row: Float, modifier: Modifier) {
  val scope = rememberCoroutineScope()
  val last = wheel.values.lastIndex.toFloat()
  val decay = remember { exponentialDecay<Float>(frictionMultiplier = 1.6f) }
  val drag = rememberDraggableState { moved ->
    val to = at.value - moved / row
    scope.launch { at.snapTo(if (wheel.loops) to else to.coerceIn(-.4f, last + .4f)) }
  }
  Spacer(
    modifier
      .fillMaxHeight()
      .draggable(
        drag,
        Orientation.Vertical,
        onDragStopped = { velocity ->
          val rolls = decay.calculateTargetValue(at.value, -velocity / row)
          val target = rolls.roundToInt().let { if (wheel.loops) it else wheel.at(it) }
          at.animateTo(target.toFloat(), SETTLE, -velocity / row)
        },
      )
      .clearAndSetSemantics {
        contentDescription = wheel.description
        stateDescription = wheel.values[wheel.position]
        progressBarRangeInfo =
          ProgressBarRangeInfo(wheel.position.toFloat(), 0f..last, wheel.values.size - 2)
        setProgress { to ->
          scope.launch { at.animateTo(to.roundToInt().toFloat().coerceIn(0f, last), SETTLE) }
          true
        }
      }
  )
}

private val SETTLE = spring<Float>(dampingRatio = .9f, stiffness = Spring.StiffnessLow)

private inline fun DrawScope.turn(
  at: Float,
  row: Float,
  measurer: TextMeasurer,
  wheel: Wheel,
  style: TextStyle,
  x: Float,
  room: Float,
  color: Color,
  visible: (Float) -> Float,
) {
  val nearest = at.roundToInt()
  for (index in nearest - 3..nearest + 3) {
    if (!wheel.loops && index !in wheel.values.indices) continue
    val text = wheel.values[wheel.at(index)]
    val far = abs(index - at)
    val alpha = visible(far)
    if (alpha > 0f) {
      val measured = measurer.measure(text, style)
      val toRight = (room - measured.size.width).coerceAtLeast(0f) / 2
      value(measured, x, size.height / 2 + (index - at) * row, sizeAt(far), color, alpha, toRight)
    }
  }
}

/** Full size under the lens, then smaller with every row. */
private fun sizeAt(far: Float): Float =
  if (far < 1) 1f - far * .41f else (.59f - (far - 1) * .24f).coerceAtLeast(.2f)

/** Digits have no descenders, so the middle of a digit is not the middle of its line. */
private fun DrawScope.value(
  text: TextLayoutResult,
  x: Float,
  y: Float,
  large: Float,
  color: Color,
  alpha: Float,
  toRight: Float,
) {
  val digit = text.layoutInput.style.fontSize.toPx() * DIGIT_HEIGHT
  translate(x, y) {
    scale(large, Offset.Zero) {
      drawText(text, color, Offset(toRight - text.size.width / 2f, digit / 2 - text.firstBaseline), alpha)
    }
  }
}

private const val DIGIT_HEIGHT = .7f
