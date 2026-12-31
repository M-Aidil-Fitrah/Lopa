package com.lopa.app.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDay
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatShortKm
import com.lopa.app.format.weekdays
import com.lopa.app.history.HistoryDay
import com.lopa.app.steps.WalkDay
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.icon
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import java.time.LocalDate
import kotlinx.coroutines.flow.map

/** One day as a bar. Too short for its [value], it only shows the [icon]. */
internal class DayBar(
  val date: LocalDate,
  val share: Float,
  val color: Color,
  val value: String,
  @param:DrawableRes val icon: Int,
  val description: String,
)

/** Distance per day, in the colour of what was done most. */
@Composable
internal fun distanceBars(days: List<HistoryDay>): List<DayBar> =
  days.map {
    val activity = it.activity ?: ActivityType.RUN
    val km = stringResource(R.string.kilometres, formatDistanceKm(it.distanceM))
    DayBar(
      it.date,
      if (it.activity == null) 0f else it.share,
      activity.color,
      formatShortKm(it.distanceM),
      activity.icon,
      "${formatDay(it.date)}, $km",
    )
  }

/** Thousands of steps per day. A day that reached the goal comes close to the top. */
@Composable
internal fun stepBars(day: WalkDay): List<DayBar> {
  val full = 1.1f * maxOf(day.goal, day.week.maxOf { it.second })
  return day.week.map { (date, steps) ->
    DayBar(
      date,
      steps / full,
      Palette.walk,
      formatShortKm(steps.toDouble()),
      R.drawable.ic_walk,
      "${formatDay(date)}, ${stringResource(R.string.steps_value, formatCount(steps))}",
    )
  }
}

@Composable
internal fun Days(days: List<DayBar>, today: LocalDate) {
  Row(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 28.dp),
    Arrangement.spacedBy(8.dp),
  ) {
    days.forEachIndexed { index, day ->
      Column(
        Modifier.weight(1f).clearAndSetSemantics { contentDescription = day.description },
        Arrangement.spacedBy(6.dp),
        Alignment.CenterHorizontally,
      ) {
        Bar(day, delayMs = 60 * index)
        Text(
          weekdays[index],
          color = if (day.date == today) Palette.text else Palette.textFaint,
          style = MaterialTheme.typography.labelMedium,
        )
      }
    }
  }
}

@Composable
private fun Bar(day: DayBar, delayMs: Int) {
  val full = if (day.share <= 0f) 0.dp else (TRACK * day.share).coerceAtLeast(32.dp)
  var grown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { grown = true }
  val duration = if (motionAllowed()) 500 else 0
  val height by
    animateDpAsState(if (grown) full else 0.dp, tween(duration, delayMs, Arriving))
  Box(
    Modifier.fillMaxWidth()
      .height(TRACK)
      .clip(RoundedCornerShape(12.dp))
      .background(Palette.surface),
    Alignment.BottomCenter,
  ) {
    if (day.share > 0f) {
      Box(
        Modifier.fillMaxWidth()
          .height(height)
          .background(day.color, RoundedCornerShape(12.dp)),
        if (full > 40.dp) Alignment.TopCenter else Alignment.Center,
      ) {
        if (full > 40.dp) {
          Text(
            day.value,
            Modifier.padding(top = 8.dp),
            color = Palette.onBright,
            maxLines = 1,
            style = MaterialTheme.typography.titleMedium,
          )
        } else {
          LopaIcon(day.icon, 16.dp, Palette.onBright)
        }
      }
    }
  }
}

private val TRACK = 88.dp
