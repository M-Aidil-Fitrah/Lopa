package com.lopa.app.ui.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.format.formatMonth
import com.lopa.app.format.stepsPerMinute
import com.lopa.app.record.Rhythm
import com.lopa.app.steps.Streak
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.filter

/** Days in a row that reached their goal, as it was on the day of the walk. */
@Composable
internal fun StreakCard(streak: Streak, date: LocalDate) {
  val since = streak.longestSince
  CheerCard(
    stringResource(R.string.days_in_a_row, streak.days),
    when {
      since == null -> stringResource(R.string.longest_yet)
      since < date.minusDays(LONG_AGO_DAYS) ->
        stringResource(
          R.string.longest_since,
          if (since.year == date.year) formatMonth(since) else "${formatMonth(since)} ${since.year}",
        )
      else -> stringResource(R.string.record_in_a_row, streak.best)
    },
    Palette.walk,
  )
}

private const val LONG_AGO_DAYS = 28L

/** Good news on a bright card, with Kilo who cheers for it. */
@Composable
internal fun CheerCard(title: String, detail: String, color: Color) {
  Box(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(color)
      .heightIn(min = 104.dp)
  ) {
    Column(
      Modifier.align(Alignment.CenterStart)
        .padding(start = 20.dp, end = 112.dp, top = 16.dp, bottom = 16.dp),
      Arrangement.spacedBy(4.dp),
    ) {
      Text(title, color = Palette.onBright, style = MaterialTheme.typography.titleLarge)
      Text(detail, color = Palette.onBright, style = MaterialTheme.typography.bodyMedium)
    }
    Kilo(
      KiloPose.CHEERING,
      Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 6.dp).size(110.dp),
    )
  }
}

/** Steps per minute over the walk. */
@Composable
internal fun RhythmCard(rhythm: Rhythm, steps: Int, movingMs: Long) {
  val average = stepsPerMinute(steps, movingMs) ?: return
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 16.dp),
    Arrangement.spacedBy(16.dp),
  ) {
    Column {
      Text(
        stringResource(R.string.step_rhythm),
        Modifier.semantics { heading() },
        color = Palette.text,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        stringResource(R.string.rhythm_detail, average, rhythm.fastestMinute),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    val top = rhythm.bars.max()
    // The differences between the minutes would not show if the bars started at zero.
    val low = (rhythm.bars.filter { it > 0 }.min() * .6f).coerceAtMost(top - 1f)
    Row(
      Modifier.fillMaxWidth().height(96.dp),
      Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
      Alignment.Bottom,
    ) {
      val fastest = rhythm.bars.indexOf(top)
      rhythm.bars.forEachIndexed { index, bar ->
        val share = ((bar - low) / (top - low)).coerceIn(.06f, 1f)
        Box(
          Modifier.weight(1f, fill = false)
            .widthIn(max = 16.dp)
            .fillMaxWidth()
            .fillMaxHeight(share)
            .background(if (index == fastest) Palette.amber else Palette.walk, CircleShape)
        )
      }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
      val style = MaterialTheme.typography.labelMedium
      Text("0", color = Palette.textFaint, style = style)
      Text(
        stringResource(R.string.minutes, (movingMs / 60_000).toInt()),
        color = Palette.textFaint,
        style = style,
      )
    }
  }
}
