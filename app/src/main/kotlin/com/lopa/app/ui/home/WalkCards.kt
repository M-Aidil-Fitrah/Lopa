package com.lopa.app.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.format.formatCount
import com.lopa.app.steps.HourSteps
import com.lopa.app.steps.WalkDay
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.Toggle
import com.lopa.app.ui.recording.nameOf
import com.lopa.app.ui.theme.Palette
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map

/** The steps of today by the hour, with the ones from a run in its colour. */
@Composable
internal fun HoursCard(day: WalkDay) {
  Column(
    Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp)
      .fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp),
    Arrangement.spacedBy(20.dp),
  ) {
    Text(
      stringResource(R.string.steps_per_hour),
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    if (day.hours.sumOf { it.steps } == 0) {
      Text(
        stringResource(R.string.steps_so_far),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    } else {
      Hours(day)
    }
  }
}

@Composable
private fun Hours(day: WalkDay) {
  val busy = day.hours.filter { it.steps >= FEW }.map { it.hour }
  val hours =
    day.hours.subList(minOf(5, busy.firstOrNull() ?: 5), maxOf(17, busy.lastOrNull() ?: 17) + 1)
  val run = day.run?.takeIf { day.runSteps > 0 }
  // A run takes so many steps that the other hours would vanish next to it. Its bar is cut short,
  // and the line beside it says how many there were. The other bars leave room for that line.
  val full = maxOf(hours.maxOf { if (it.runSteps > 0) 0 else it.steps }, ENOUGH_TO_SEE) / QUIET_SHARE
  val runHour = hours.indexOf(hours.maxBy { it.runSteps })
  Box {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(Modifier.fillMaxWidth().height(CHART), verticalAlignment = Alignment.Bottom) {
        hours.forEach { HourBar(it, if (run == null) full * QUIET_SHARE else full, Modifier.weight(1f)) }
      }
      Row(Modifier.fillMaxWidth()) {
        hours.forEachIndexed { index, it ->
          val named = index == 0 || it.hour == 8 || it.hour == 12 || index == hours.lastIndex
          Text(
            if (named) "${it.hour}".padStart(2, '0') else "",
            Modifier.weight(1f).clearAndSetSemantics {}.wrapContentWidth(unbounded = true),
            color = Palette.textSecond,
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
    if (run != null) {
      val name = nameOf(run).let { if (run.name == null) it.lowercase() else it }
      val early = runHour < hours.size / 2
      val bars = if (early) (runHour + 1f) / hours.size else 1 - runHour.toFloat() / hours.size
      Row(Modifier.fillMaxWidth(), if (early) Arrangement.End else Arrangement.Start) {
        Text(
          stringResource(R.string.steps_of_run, formatCount(day.runSteps), name),
          Modifier.fillMaxWidth(1 - bars).padding(horizontal = 8.dp),
          color = Palette.textSecond,
          textAlign = if (early) TextAlign.Start else TextAlign.End,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

@Composable
private fun HourBar(hour: HourSteps, full: Float, modifier: Modifier) {
  val walked by animateFloatAsState((hour.steps - hour.runSteps) / full, tween(600, 0, Arriving))
  val ran by animateFloatAsState(hour.runSteps / full, tween(600, 0, Arriving))
  val label = stringResource(R.string.hour_and_steps, "${hour.hour}.00", formatCount(hour.steps))
  Box(
    modifier
      .fillMaxHeight()
      .clearAndSetSemantics { contentDescription = label }
      .drawBehind {
        val width = minOf(18.dp.toPx(), size.width * .7f)
        val left = (size.width - width) / 2
        val tall = (walked + ran).coerceAtMost(1f) * size.height
        if (hour.steps == 0) return@drawBehind
        val height = maxOf(tall, 4.dp.toPx())
        val bar =
          Path().apply {
            addRoundRect(
              RoundRect(
                Rect(left, size.height - height, left + width, size.height),
                CornerRadius(minOf(6.dp.toPx(), height / 2)),
              )
            )
          }
        clipPath(bar) {
          drawRect(Palette.run)
          val shrink = 1 / maxOf(1f, walked + ran)
          val walk = if (hour.runSteps == 0) size.height else walked * shrink * size.height
          drawRect(Palette.walk, Offset(0f, size.height - walk), Size(size.width, walk))
          if (walked + ran > 1f) {
            val cut = size.height * CUT_AT
            val slope = width * .3f
            drawLine(
              Palette.surface,
              Offset(left - 2, cut + slope),
              Offset(left + width + 2, cut - slope),
              3.dp.toPx(),
            )
          }
        }
      }
  )
}

private val CHART = 120.dp
private const val QUIET_SHARE = .55f
private const val CUT_AT = .3f

/** One step in a quiet hour is no reason for a tall bar. */
private const val ENOUGH_TO_SEE = 200

/** Fewer steps than this do not make the chart start earlier or end later. */
private const val FEW = 50

@Composable
internal fun MoveCard(on: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)
      .fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.surface)
      .toggleable(on, role = Role.Switch, onValueChange = onChange)
      .heightIn(min = 80.dp)
      .padding(horizontal = 20.dp, vertical = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(R.drawable.ic_watch, 24.dp, Palette.walkAccent)
    Column(Modifier.weight(1f)) {
      Text(
        stringResource(R.string.remind_to_move),
        color = Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        stringResource(R.string.remind_to_move_detail),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    Toggle(on, Palette.walk)
  }
}

/** Steps need a permission, and this is why. */
@Composable
internal fun CountStepsCard(onAllow: () -> Unit) {
  Column(
    Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp)
      .fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(20.dp),
    Arrangement.spacedBy(16.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        stringResource(R.string.count_all_day),
        color = Palette.text,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        stringResource(R.string.count_all_day_detail),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    BigButton(stringResource(R.string.allow_steps), onAllow, color = Palette.walk, height = 56.dp)
  }
}
