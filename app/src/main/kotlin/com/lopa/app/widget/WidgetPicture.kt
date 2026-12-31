package com.lopa.app.widget

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatRoundKm
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.drawKilo
import com.lopa.app.ui.share.fitting
import com.lopa.app.ui.share.line
import com.lopa.app.ui.share.small
import com.lopa.app.ui.theme.Colors
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The widgets, with the size they have in the design. */
enum class WidgetKind(val width: Int, val height: Int) {
  WEEK(372, 176),
  START(180, 180),
  STEPS(180, 180),
}

/** Draws a widget that fills the canvas, however large the launcher makes it. */
internal fun DrawScope.drawWidget(
  kind: WidgetKind,
  facts: WidgetFacts,
  colors: Colors,
  context: Context,
  text: TextMeasurer,
) {
  val s = minOf(size.width / kind.width, size.height / kind.height)
  val card = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(32 * s))) }
  clipPath(card) {
    when (kind) {
      WidgetKind.WEEK -> week(facts, colors, context, text, s)
      WidgetKind.START -> start(context, text, s)
      WidgetKind.STEPS -> steps(facts, context, text, s)
    }
  }
}

/** What someone hears who cannot see the picture. */
internal fun Context.describe(kind: WidgetKind, facts: WidgetFacts): String =
  when (kind) {
    WidgetKind.WEEK ->
      getString(
        R.string.widget_week_spoken,
        formatDistanceKm(facts.distanceM),
        weekDetail(facts),
        daysText(facts),
      )
    WidgetKind.START -> getString(R.string.start_run)
    WidgetKind.STEPS ->
      if (facts.steps == null) getString(R.string.widget_count_steps)
      else
        getString(
          R.string.widget_steps_spoken,
          formatCount(facts.steps),
          getString(R.string.from_goal_today, formatCount(facts.stepGoal)),
        )
  }

private fun Context.weekDetail(facts: WidgetFacts): String =
  if (facts.goalM == null) getString(R.string.widget_km_this_week)
  else getString(R.string.widget_from_goal, formatRoundKm(facts.goalM.toDouble()))

private fun Context.daysText(facts: WidgetFacts): String =
  if (facts.streak > 0) getString(R.string.days_in_a_row, facts.streak)
  else getString(R.string.widget_active_days, facts.activeDays)

private fun DrawScope.week(
  facts: WidgetFacts,
  colors: Colors,
  context: Context,
  text: TextMeasurer,
  s: Float,
) {
  drawRect(colors.ground)
  val middle = Offset(size.width - 102 * s, size.height)
  val other = if (facts.activity == ActivityType.RUN) Palette.walk else Palette.run
  val inks = listOf(facts.activity.color, other, colors.amber, colors.red)
  inks.forEachIndexed { index, ink ->
    val radius = (124 - 22 * index) * s
    lane(middle, radius, 1f, colors.surface, 16 * s)
    lane(middle, radius, facts.lanes[index], ink, 16 * s)
  }
  // Further left he would stand on the figures, further right he would leave the widget.
  val at = (180 * facts.lanes[0]).coerceIn(50f, 110f) * PI.toFloat() / 180f
  val feet = middle + Offset(-cos(at), -sin(at)) * (KILO_LANE * s)
  drawKilo(KiloPose.RUNNING, feet - Offset(KILO * .5f, KILO * KILO_FEET) * s, KILO * s)

  val room = middle.x - (132 + 20 + 10) * s
  drawText(text.fitting(this, formatDistanceKm(facts.distanceM), 48 * s, room, colors.text), topLeft = Offset(20 * s, 16 * s))
  drawText(text.line(this, context.weekDetail(facts), small(16 * s, FontWeight.Normal), colors.textSecond), topLeft = Offset(20 * s, 73 * s))
  val days = text.line(this, context.daysText(facts), small(14 * s, FontWeight.Normal), colors.text)
  drawText(days, topLeft = Offset(20 * s, size.height - 20 * s - days.size.height))
}

private fun DrawScope.lane(middle: Offset, radius: Float, share: Float, color: Color, width: Float) =
  drawArc(
    color,
    startAngle = 180f,
    sweepAngle = 180f * share,
    useCenter = false,
    topLeft = middle - Offset(radius, radius),
    size = Size(radius * 2, radius * 2),
    style = Stroke(width),
  )

private fun DrawScope.start(context: Context, text: TextMeasurer, s: Float) {
  drawRect(Palette.run)
  icon(context, R.drawable.ic_run, Offset(20 * s, 20 * s), 44 * s)
  val words = text.line(this, context.getString(R.string.start_run), small(20 * s, FontWeight.SemiBold), Palette.onBright)
  drawText(words, topLeft = Offset(20 * s, size.height - 20 * s - words.size.height))
}

private fun DrawScope.steps(facts: WidgetFacts, context: Context, text: TextMeasurer, s: Float) {
  drawRect(Palette.walk)
  if (facts.steps == null) {
    icon(context, R.drawable.ic_walk, Offset(20 * s, 20 * s), 44 * s)
    val words = text.line(this, context.getString(R.string.widget_count_steps), small(16 * s, FontWeight.SemiBold), Palette.onBright)
    drawText(words, topLeft = Offset(20 * s, size.height - 20 * s - words.size.height))
    return
  }
  val room = size.width - 40 * s
  drawText(text.fitting(this, formatCount(facts.steps), 48 * s, room, Palette.onBright), topLeft = Offset(20 * s, 14 * s))
  drawText(text.line(this, context.getString(R.string.steps_unit), small(16 * s, FontWeight.Normal), Palette.onBright), topLeft = Offset(20 * s, 71 * s))
  val bar = Offset(20 * s, size.height - 36 * s)
  val round = CornerRadius(6 * s)
  drawRoundRect(Palette.onBright.copy(alpha = .2f), bar, Size(room, 12 * s), round)
  val share = (facts.steps.toFloat() / facts.stepGoal).coerceIn(0f, 1f)
  if (share > 0) drawRoundRect(Palette.onBright, bar, Size(maxOf(room * share, 12 * s), 12 * s), round)
}

private fun DrawScope.icon(context: Context, @DrawableRes icon: Int, at: Offset, side: Float) {
  val drawable = context.getDrawable(icon)?.mutate() ?: return
  drawable.setTint(Palette.onBright.toArgb())
  drawable.setBounds(0, 0, side.toInt(), side.toInt())
  translate(at.x, at.y) { drawable.draw(drawContext.canvas.nativeCanvas) }
}

private const val KILO = 96f

/** Where the feet are in the picture of Kilo running, from the top. */
private const val KILO_FEET = .8f

/** The feet land inside the outer lane. */
private const val KILO_LANE = 122f
