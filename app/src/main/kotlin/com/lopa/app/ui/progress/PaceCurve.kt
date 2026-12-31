package com.lopa.app.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatShortDay
import com.lopa.app.format.formatShortMonth
import com.lopa.app.progress.PaceTrend
import com.lopa.app.progress.TrendSpan
import com.lopa.app.progress.starts
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.kilo.Angles
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.anglesOf
import com.lopa.app.ui.kilo.drawKilo
import com.lopa.app.ui.kilo.goForward
import com.lopa.app.ui.kilo.reachDown
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate

/** The pace of every week as a hill. Faster is higher, and Kilo runs up to where you are now. */
@Composable
fun PaceCurve(trend: PaceTrend, span: TrendSpan, today: LocalDate, modifier: Modifier = Modifier) {
  val paces = trend.points.map { it.secPerKm }
  val scale = remember(paces) { paceScale(paces) }
  var shown by rememberSaveable { mutableStateOf<TrendSpan?>(null) }
  val drawn = remember { Animatable(if (shown == span) 1f else 0f) }
  val moves = motionAllowed()
  LaunchedEffect(span, moves) {
    if (moves && shown != span) {
      drawn.snapTo(0f)
      drawn.animateTo(1f, tween(1_100, 60, Arriving))
    } else {
      drawn.snapTo(1f)
    }
    shown = span
  }
  val measurer = rememberTextMeasurer()
  val small = MaterialTheme.typography.labelMedium.copy(color = Palette.textFaint)
  val medium = MaterialTheme.typography.bodyMedium.copy(color = Palette.textSecond)
  val strong = MaterialTheme.typography.titleMedium.copy(color = Palette.text)
  val dates =
    remember(span, today) {
      val starts = span.starts(today)
      listOf(0, starts.lastIndex * 3 / 7, starts.lastIndex).map {
        val name = if (span == TrendSpan.YEAR) formatShortMonth(starts[it]) else formatShortDay(starts[it])
        it / starts.lastIndex.toFloat() to name
      }
    }
  val description =
    stringResource(R.string.pace_from_to, formatPace(paces.first()), formatPace(paces.last()))
  val angles = remember { anglesOf() }
  Spacer(
    modifier
      .fillMaxWidth()
      .height(KILO_ROOM + HILL + DATES)
      .clearAndSetSemantics { contentDescription = description }
      .drawBehind {
        val left = SIDE.toPx()
        val wide = size.width - left - END.toPx()
        val top = KILO_ROOM.toPx()
        val bottom = top + HILL.toPx()
        val x = FloatArray(paces.size) { left + trend.points[it].at * wide }
        val y = FloatArray(paces.size) { top + scale.down(paces[it]) * SLOPE.toPx() }

        marks(scale, measurer, small, y.first())
        dates.forEach { (at, name) ->
          centred(measurer, name, medium, left + at * wide, bottom + 8.dp.toPx())
        }

        val line = curve(x, y)
        val whole = PathMeasure().apply { setPath(line, false) }
        val tip = tipOf(whole, drawn.value, Offset(x.last(), y.last()))
        clipRect(right = tip.x) { hill(line, x, bottom) }
        if (paces.size > 1) {
          centred(measurer, formatPace(paces.first()), strong, x.first(), y.first() - 36.dp.toPx())
          val part = Path()
          whole.getSegment(0f, whole.length * drawn.value, part)
          val line = Stroke(LINE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
          drawPath(part, Palette.run, style = line)
        } else {
          drawCircle(Palette.run, LINE.toPx() / 2, tip)
        }
        kilo(angles, tip - Offset(0f, LINE.toPx() / 2), running = drawn.value < 1f)
      }
  )
}

private val KILO_ROOM = 104.dp
private val HILL = 230.dp
private val SLOPE = 140.dp
private val DATES = 32.dp
private val SIDE = 44.dp
private val END = 68.dp
private val LINE = 12.dp

private fun curve(x: FloatArray, y: FloatArray): Path {
  val slopes = slopes(x, y)
  return Path().apply {
    moveTo(x[0], y[0])
    for (i in 1..x.lastIndex) {
      val third = (x[i] - x[i - 1]) / 3
      cubicTo(
        x[i - 1] + third,
        y[i - 1] + slopes[i - 1] * third,
        x[i] - third,
        y[i] - slopes[i] * third,
        x[i],
        y[i],
      )
    }
  }
}

private fun tipOf(line: PathMeasure, share: Float, last: Offset): Offset =
  if (share >= 1f || line.length == 0f) last else line.getPosition(line.length * share)

/** The round paces, each with its line. A name that would run into the first pace stays away. */
private fun DrawScope.marks(scale: PaceScale, measurer: TextMeasurer, style: TextStyle, startY: Float) {
  scale.marks.forEach {
    val y = KILO_ROOM.toPx() + scale.down(it) * SLOPE.toPx()
    drawLine(Palette.raised, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    val name = measurer.measure(formatPace(it), style)
    val top = y - name.size.height - 2.dp.toPx()
    val taken = startY - 33.dp.toPx()..startY - 6.dp.toPx()
    if (top + name.size.height < taken.start || top > taken.endInclusive) {
      drawText(name, topLeft = Offset(20.dp.toPx(), top))
    }
  }
}

/** The hill under the line, with older lanes in it. */
private fun DrawScope.hill(line: Path, x: FloatArray, bottom: Float) {
  if (x.size < 2) return
  val under =
    Path().apply {
      addPath(line)
      lineTo(x.last(), bottom)
      lineTo(x.first(), bottom)
      close()
    }
  drawPath(under, Palette.run, alpha = .14f)
  clipRect(bottom = bottom) {
    repeat(3) {
      translate(top = (it + 1) * 34.dp.toPx()) {
        drawPath(line, Palette.lane, alpha = .45f, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
      }
    }
  }
}

private fun DrawScope.centred(measurer: TextMeasurer, text: String, style: TextStyle, x: Float, top: Float) {
  val name = measurer.measure(text, style)
  val left = (x - name.size.width / 2).coerceIn(20.dp.toPx(), size.width - 20.dp.toPx() - name.size.width)
  drawText(name, topLeft = Offset(left, top))
}

/** Kilo with its hooves at [ground]. */
internal fun DrawScope.kilo(
  angles: Angles,
  ground: Offset,
  running: Boolean,
  side: Float = 96.dp.toPx(),
  pose: KiloPose = KiloPose.RUNNING,
) {
  val height =
    if (running) {
      angles.goForward(ground.x / side, 1f)
    } else {
      for (i in angles.indices) angles[i] = pose.angles[i]
      angles.reachDown()
    }
  translate(ground.x, ground.y) {
    scale(side / 240, Offset.Zero) { translate(0f, -height) { drawKilo(angles) } }
  }
}
