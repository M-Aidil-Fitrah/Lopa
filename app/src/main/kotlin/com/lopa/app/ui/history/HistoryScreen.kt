package com.lopa.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDay
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatMonth
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatRowDate
import com.lopa.app.format.formatWeek
import com.lopa.app.format.monday
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.format.weekdays
import com.lopa.app.history.History
import com.lopa.app.history.HistoryDay
import com.lopa.app.history.HistoryWeek
import com.lopa.app.history.historyOf
import com.lopa.app.ui.recording.nameOf
import com.lopa.app.ui.theme.LopaTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@Composable
fun HistoryRoute(onBack: () -> Unit, onOpen: (String) -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  recordings?.let { HistoryScreen(it, LocalDate.now(), onBack, onOpen) }
}

@Composable
private fun HistoryScreen(
  recordings: List<RecordingEntity>,
  today: LocalDate,
  onBack: () -> Unit = {},
  onOpen: (String) -> Unit = {},
) {
  var only by rememberSaveable { mutableStateOf<ActivityType?>(null) }
  val zone = ZoneId.systemDefault()
  val history = remember(recordings, only, today, zone) { historyOf(recordings, only, today, zone) }
  val safe = WindowInsets.safeDrawing.asPaddingValues()
  LazyColumn(
    Modifier.fillMaxSize().padding(horizontal = 20.dp),
    contentPadding =
      PaddingValues(
        top = safe.calculateTopPadding() + 8.dp,
        bottom = safe.calculateBottomPadding() + 20.dp,
      ),
  ) {
    item {
      Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(R.string.history), style = MaterialTheme.typography.headlineMedium)
        TextButton(onBack) { Text(stringResource(R.string.back)) }
      }
    }
    if (recordings.isEmpty()) {
      item { Text(stringResource(R.string.no_recordings), Modifier.padding(top = 16.dp)) }
    } else {
      item { Month(history, only, today) }
      item { Filter(only) { only = it } }
      if (history.weeks.isEmpty()) item { Text(stringResource(R.string.none_of_this_kind)) }
      history.weeks.forEach { week ->
        item(key = week.monday.toString()) { WeekTitle(week, today) }
        items(week.recordings, key = { it.id }) { recording ->
          Recording(recording, today, zone) { onOpen(recording.id) }
          HorizontalDivider()
        }
      }
    }
  }
}

@Composable
private fun Month(history: History, only: ActivityType?, today: LocalDate) {
  val count =
    when (only) {
      null -> R.string.km_of_recordings
      ActivityType.RUN -> R.string.km_of_runs
      ActivityType.WALK -> R.string.km_of_walks
    }
  Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
    Text(formatMonth(today), style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        formatDistanceKm(history.monthDistanceM),
        Modifier.alignByBaseline(),
        style = MaterialTheme.typography.displayMedium,
      )
      Text(stringResource(count, history.monthCount), Modifier.alignByBaseline())
    }
    Calendar(history.days, today)
    Row(
      Modifier.padding(top = 8.dp),
      Arrangement.spacedBy(16.dp),
      Alignment.CenterVertically,
    ) {
      Legend(ActivityType.RUN, R.string.run)
      Legend(ActivityType.WALK, R.string.walk)
      Text(stringResource(R.string.bigger_is_further), style = MaterialTheme.typography.bodySmall)
    }
  }
}

@Composable
private fun Legend(activity: ActivityType, label: Int) {
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).background(colorOf(activity), CircleShape))
    Text(stringResource(label), style = MaterialTheme.typography.bodySmall)
  }
}

@Composable
private fun Calendar(days: List<HistoryDay>, today: LocalDate) {
  val blanks = List(days.first().date.dayOfWeek.value - 1) { null }
  Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
      weekdays.forEach {
        Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
      }
    }
    (blanks + days).chunked(7).forEach { week ->
      Row(Modifier.fillMaxWidth()) {
        week.forEach { Day(it, it?.date == today, Modifier.weight(1f)) }
        repeat(7 - week.size) { Box(Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun Day(day: HistoryDay?, isToday: Boolean, modifier: Modifier) {
  val km = day?.let { formatDistanceKm(it.distanceM) }
  val description =
    if (day?.activity != null) "${formatDay(day.date)}, ${stringResource(R.string.kilometres, km!!)}" else null
  Box(
    modifier.height(44.dp).clearAndSetSemantics {
      if (description != null) contentDescription = description
    },
    Alignment.Center,
  ) {
    if (day != null) {
      val ring = if (isToday) MaterialTheme.colorScheme.onSurface else Color.Transparent
      val color = day.activity?.let { colorOf(it) } ?: MaterialTheme.colorScheme.outlineVariant
      val size = if (day.activity == null) 4.dp else lerp(14.dp, 36.dp, day.share)
      Box(Modifier.border(2.dp, ring, CircleShape).padding(4.dp)) {
        Box(Modifier.size(size).background(color, CircleShape))
      }
    }
  }
}

@Composable
private fun Filter(only: ActivityType?, onChange: (ActivityType?) -> Unit) {
  Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
    listOf(null to R.string.all, ActivityType.RUN to R.string.run, ActivityType.WALK to R.string.walk)
      .forEach { (option, label) ->
        FilterChip(
          selected = option == only,
          onClick = { onChange(option) },
          label = { Text(stringResource(label)) },
        )
      }
  }
}

@Composable
private fun WeekTitle(week: HistoryWeek, today: LocalDate) {
  val title =
    when (week.monday) {
      today.monday() -> stringResource(R.string.this_week)
      today.monday().minusWeeks(1) -> stringResource(R.string.last_week)
      else -> formatWeek(week.monday, today)
    }
  Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp), Arrangement.SpaceBetween) {
    Text(title, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium)
    Text(
      stringResource(R.string.kilometres, formatDistanceKm(week.distanceM)),
      Modifier.alignByBaseline(),
    )
  }
}

@Composable
private fun Recording(recording: RecordingEntity, today: LocalDate, zone: ZoneId, onOpen: () -> Unit) {
  val start = formatRowDate(recording.startedAtMs, today, zone, stringResource(R.string.today))
  val detail =
    if (recording.activity == ActivityType.RUN) {
      val pace = formatPace(paceSecPerKm(recording.distanceM, recording.movingMs))
      stringResource(R.string.pace_per_km, pace)
    } else {
      stringResource(R.string.minutes, recording.movingMs / 60_000)
    }
  Row(
    Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    Box(Modifier.size(10.dp).background(colorOf(recording.activity), CircleShape))
    Column(Modifier.weight(1f)) {
      Text(nameOf(recording), style = MaterialTheme.typography.titleMedium)
      Text(start, style = MaterialTheme.typography.bodyMedium)
    }
    Column(horizontalAlignment = Alignment.End) {
      Text(
        stringResource(R.string.kilometres, formatDistanceKm(recording.distanceM)),
        style = MaterialTheme.typography.titleMedium,
      )
      Text(detail, style = MaterialTheme.typography.bodyMedium)
    }
  }
}

@Composable
private fun colorOf(activity: ActivityType): Color =
  if (activity == ActivityType.RUN) MaterialTheme.colorScheme.primary
  else MaterialTheme.colorScheme.tertiary

@Preview(name = "riwayat", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun HistoryPreview() = LopaTheme(darkTheme = true) {
  fun recording(start: String, meters: Double, minutes: Long, walk: Boolean = false, name: String? = null) =
    RecordingEntity(
      id = start,
      activity = if (walk) ActivityType.WALK else ActivityType.RUN,
      startedAtMs = LocalDateTime.parse(start).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
      endedAtMs = 1,
      distanceM = meters,
      movingMs = minutes * 60_000,
      updatedAtMs = 0,
      name = name,
    )
  Surface {
    HistoryScreen(
      listOf(
        recording("2026-12-30T05:24", 8_020.0, 43),
        recording("2026-12-29T17:10", 3_100.0, 37, walk = true),
        recording("2026-12-26T05:40", 12_040.0, 68, name = "Lari jauh keliling kota bersama teman lama"),
        recording("2026-12-22T05:30", 5_200.0, 28),
        recording("2026-12-10T19:30", 900.0, 11, walk = true),
        recording("2026-11-28T06:00", 4_630.0, 25),
      ),
      LocalDate.of(2026, 12, 30),
    )
  }
}

@Preview(name = "riwayat kosong", widthDp = 412, heightDp = 400, showBackground = true)
@Composable
private fun EmptyHistoryPreview() = LopaTheme(darkTheme = true) {
  Surface { HistoryScreen(emptyList(), LocalDate.of(2026, 12, 30)) }
}
