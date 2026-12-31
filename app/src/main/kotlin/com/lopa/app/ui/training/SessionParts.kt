package com.lopa.app.ui.training

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.format.formatDayName
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatRoundKm
import com.lopa.app.format.formatTime
import com.lopa.app.training.Intervals
import com.lopa.app.training.PlannedDay
import com.lopa.app.training.Session
import com.lopa.app.training.SessionKind
import com.lopa.app.ui.home.rainOf
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.theme.Palette
import com.lopa.app.weather.BestHour
import java.time.LocalDate

/** "Interval" */
@get:StringRes
internal val SessionKind.title: Int
  get() =
    when (this) {
      SessionKind.EASY -> R.string.easy_session
      SessionKind.WALK -> R.string.walk
      SessionKind.LONG -> R.string.long_session
      SessionKind.REST -> R.string.rest
      SessionKind.INTERVALS -> R.string.interval
      SessionKind.TEMPO -> R.string.tempo_session
      SessionKind.RACE -> R.string.race_session
    }

internal val SessionKind.color: Color
  get() =
    when (this) {
      SessionKind.EASY,
      SessionKind.LONG -> Palette.run
      SessionKind.WALK -> Palette.walk
      SessionKind.REST -> Palette.lane
      else -> Palette.red
    }

/** "6 × 400 m" or "5 km" */
@Composable
private fun sizeOf(session: Session): String =
  (session.workout as? Intervals)?.let { stringResource(R.string.interval_value, it.repeats, it.repeatM) }
    ?: stringResource(R.string.kilometres, formatRoundKm(session.distanceM.toDouble()))

/** "5 km, pace 5:55" */
@Composable
internal fun detailOf(session: Session): String =
  when (session.kind) {
    SessionKind.REST -> stringResource(R.string.rest_session_detail)
    SessionKind.WALK -> stringResource(R.string.at_ease, sizeOf(session))
    else ->
      stringResource(R.string.size_and_pace, sizeOf(session), formatPace(session.paceSecPerKm))
  }

/** What will be trained next, on the home screen. */
@Composable
internal fun NextSession(
  day: PlannedDay,
  today: LocalDate,
  best: BestHour?,
  modifier: Modifier,
  onOpen: () -> Unit,
) {
  val name = stringResource(day.session.kind.title).lowercase()
  val date =
    when (day.date) {
      today -> stringResource(R.string.today)
      today.plusDays(1) -> stringResource(R.string.tomorrow)
      else -> formatDayName(day.date)
    }
  Row(
    modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(22.dp))
      .background(Palette.surface)
      .clickable(role = Role.Button, onClick = onOpen)
      .heightIn(min = 80.dp)
      .band(day.session.kind.color)
      .padding(start = 28.dp, end = 20.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
      Text(
        if (day.session.kind == SessionKind.INTERVALS) "$date, $name ${sizeOf(day.session)}"
        else "$date, $name",
        color = Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        when {
          best != null ->
            stringResource(R.string.best_hour, formatTime(best.time), best.temperature, rainOf(best))
          day.session.kind == SessionKind.INTERVALS ->
            stringResource(R.string.pace_each_repeat, formatPace(day.session.paceSecPerKm))
          else -> detailOf(day.session)
        },
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    LopaIcon(R.drawable.ic_chevron, 20.dp, Palette.textSecond)
  }
}

/** A stripe of [color] along the left side. */
internal fun Modifier.band(color: Color) = drawBehind {
  drawRect(color, size = Size(8.dp.toPx(), size.height))
}
