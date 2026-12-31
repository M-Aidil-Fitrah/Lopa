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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDay
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatMonth
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatRoundKm
import com.lopa.app.format.formatRowDate
import com.lopa.app.format.formatShortKm
import com.lopa.app.format.formatWeek
import com.lopa.app.format.monday
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.format.weekdays
import com.lopa.app.history.History
import com.lopa.app.history.HistoryDay
import com.lopa.app.history.HistoryWeek
import com.lopa.app.history.historyOf
import com.lopa.app.progress.WeekGoal
import com.lopa.app.progress.recordsOf
import com.lopa.app.route.RoutePoint
import com.lopa.app.ui.MainScreen
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.map.RouteShape
import com.lopa.app.ui.parts.NAV_BAR_SPACE
import com.lopa.app.ui.parts.Segments
import com.lopa.app.ui.parts.Tab
import com.lopa.app.ui.parts.label
import com.lopa.app.ui.progress.nameOf
import com.lopa.app.ui.recording.nameOf
import com.lopa.app.ui.recording.previewRoute
import com.lopa.app.ui.recording.rememberRoute
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@Composable
fun HistoryRoute(onOpen: (String) -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(emptyList())
  val goal by app.goals.week.collectAsStateWithLifecycle(WeekGoal())
  var today by remember { mutableStateOf(LocalDate.now()) }
  LifecycleResumeEffect(Unit) {
    today = LocalDate.now()
    onPauseOrDispose {}
  }
  recordings?.let { HistoryScreen(it, today, efforts, goal, onOpen) { id -> rememberRoute(id) } }
}

@Composable
private fun HistoryScreen(
  recordings: List<RecordingEntity>,
  today: LocalDate,
  efforts: List<Effort> = emptyList(),
  goal: WeekGoal = WeekGoal(),
  onOpen: (String) -> Unit = {},
  routeOf: @Composable (String) -> List<RoutePoint>? = { null },
) {
  var only by rememberSaveable { mutableStateOf<ActivityType?>(null) }
  val zone = ZoneId.systemDefault()
  val history = remember(recordings, only, today, zone) { historyOf(recordings, only, today, zone) }
  val records =
    remember(efforts) {
      // Of several records the longest one is worth the line.
      recordsOf(efforts).values.sortedBy { it.distance }.associate { it.recordingId to it.distance }
    }
  val safe = WindowInsets.safeDrawing.asPaddingValues()
  LazyColumn(
    Modifier.fillMaxSize().background(Palette.ground).padding(horizontal = 20.dp),
    contentPadding =
      PaddingValues(
        top = safe.calculateTopPadding() + 12.dp,
        bottom = safe.calculateBottomPadding() + NAV_BAR_SPACE,
      ),
  ) {
    item {
      Text(
        stringResource(R.string.history),
        Modifier.semantics { heading() },
        color = Palette.text,
        style = MaterialTheme.typography.headlineMedium,
      )
    }
    if (recordings.isEmpty()) {
      item { Nothing(Modifier.fillParentMaxHeight(.7f)) }
      return@LazyColumn
    }
    item { Month(history, only, today) }
    item { Filter(only) { only = it } }
    if (history.weeks.isEmpty()) {
      item {
        Text(
          stringResource(R.string.none_of_this_kind),
          Modifier.padding(top = 24.dp),
          color = Palette.textSecond,
          style = MaterialTheme.typography.bodyLarge,
        )
      }
    }
    history.weeks.forEach { week ->
      item(key = week.monday.toString()) { WeekTitle(week, today, only, goal) }
      itemsIndexed(week.recordings, key = { _, it -> it.id }) { index, recording ->
        val shape = cardPart(first = index == 0, last = index == week.recordings.lastIndex)
        Recording(recording, today, zone, routeOf(recording.id), records[recording.id], shape) {
          onOpen(recording.id)
        }
      }
    }
  }
}

/** The rows of a week look like one card. */
private fun cardPart(first: Boolean, last: Boolean): RoundedCornerShape {
  val top = if (first) 28.dp else 0.dp
  val bottom = if (last) 28.dp else 0.dp
  return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun Nothing(modifier: Modifier) {
  Column(
    modifier.fillMaxWidth(),
    Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
  ) {
    Kilo(KiloPose.RESTING, Modifier.size(220.dp))
    Text(
      stringResource(R.string.no_recordings),
      Modifier.padding(horizontal = 24.dp),
      color = Palette.textSecond,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.bodyLarge,
    )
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
  Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
    Text(
      formatMonth(today),
      color = Palette.textSecond,
      style = MaterialTheme.typography.titleLarge,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        formatDistanceKm(history.monthDistanceM),
        Modifier.alignByBaseline(),
        color = Palette.text,
        style = Numbers.large,
      )
      Text(
        stringResource(count, history.monthCount),
        Modifier.alignByBaseline(),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyLarge,
      )
    }
    Calendar(history.days, today)
    Row(
      Modifier.padding(top = 8.dp, start = 8.dp),
      Arrangement.spacedBy(16.dp),
      Alignment.CenterVertically,
    ) {
      Legend(ActivityType.RUN, R.string.run)
      Legend(ActivityType.WALK, R.string.walk)
      Quiet(stringResource(R.string.bigger_is_further))
    }
  }
}

@Composable
private fun Quiet(text: String) {
  Text(text, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Legend(activity: ActivityType, label: Int) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.size(10.dp).background(activity.color, CircleShape))
    Quiet(stringResource(label))
  }
}

@Composable
private fun Calendar(days: List<HistoryDay>, today: LocalDate) {
  val blanks = List(days.first().date.dayOfWeek.value - 1) { null }
  Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
      weekdays.forEachIndexed { index, name ->
        Text(
          name,
          Modifier.weight(1f),
          color = if (index == today.dayOfWeek.value - 1) Palette.text else Palette.textFaint,
          textAlign = TextAlign.Center,
          style = MaterialTheme.typography.labelMedium,
        )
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
    if (day?.activity != null) {
      "${formatDay(day.date)}, ${stringResource(R.string.kilometres, km!!)}"
    } else null
  Box(
    modifier.height(44.dp).clearAndSetSemantics {
      if (description != null) contentDescription = description
    },
    Alignment.Center,
  ) {
    if (day == null) return@Box
    val activity = day.activity
    val size = if (activity == null) 6.dp else lerp(16.dp, 36.dp, day.share)
    if (isToday) {
      val ring = if (activity == null) 24.dp else size + 8.dp
      Box(Modifier.size(ring).border(2.dp, Palette.strong, CircleShape))
    }
    Box(
      Modifier.size(size).background(activity?.color ?: Palette.raised, CircleShape),
      Alignment.Center,
    ) {
      // Only the big dots have room for a figure.
      if (size >= 30.dp) {
        Text(
          formatShortKm(day.distanceM).substringBefore(','),
          color = Palette.onBright,
          maxLines = 1,
          style = MaterialTheme.typography.titleSmall,
        )
      }
    }
  }
}

@Composable
private fun Filter(only: ActivityType?, onChange: (ActivityType?) -> Unit) {
  val options = listOf(null, ActivityType.RUN, ActivityType.WALK)
  Segments(
    listOf(R.string.all, R.string.run, R.string.walk).map { stringResource(it) },
    options.indexOf(only),
    { onChange(options[it]) },
    Modifier.padding(top = 20.dp).fillMaxWidth(.7f),
  )
}

@Composable
private fun WeekTitle(week: HistoryWeek, today: LocalDate, only: ActivityType?, goal: WeekGoal) {
  val title =
    when (week.monday) {
      today.monday() -> stringResource(R.string.this_week)
      today.monday().minusWeeks(1) -> stringResource(R.string.last_week)
      else -> formatWeek(week.monday, today)
    }
  Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp), Arrangement.SpaceBetween) {
    Text(
      title,
      Modifier.alignByBaseline(),
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    Text(
      weekTotal(week, today, only, goal),
      Modifier.alignByBaseline(),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

/** This week next to its goal, which counts running and walking apart. */
@Composable
private fun weekTotal(
  week: HistoryWeek,
  today: LocalDate,
  only: ActivityType?,
  goal: WeekGoal,
): String {
  val goalM = if (only == ActivityType.WALK) goal.walkM else goal.runM
  if (goalM == null || week.monday != today.monday()) {
    return stringResource(R.string.kilometres, formatDistanceKm(week.distanceM))
  }
  val kind = only ?: ActivityType.RUN
  val doneM = week.recordings.filter { it.activity == kind }.sumOf { it.distanceM }
  val done = stringResource(R.string.km_of_goal, formatDistanceKm(doneM), formatRoundKm(goalM.toDouble()))
  return if (only == null) "${stringResource(kind.label)} $done" else done
}

@Composable
private fun Recording(
  recording: RecordingEntity,
  today: LocalDate,
  zone: ZoneId,
  route: List<RoutePoint>?,
  record: RaceDistance?,
  shape: RoundedCornerShape,
  onOpen: () -> Unit,
) {
  val start = formatRowDate(recording.startedAtMs, today, zone, stringResource(R.string.today))
  val detail =
    if (recording.activity == ActivityType.RUN) {
      val pace = formatPace(paceSecPerKm(recording.distanceM, recording.movingMs))
      stringResource(R.string.pace_per_km, pace)
    } else {
      stringResource(R.string.minutes, recording.movingMs / 60_000)
    }
  Row(
    Modifier.fillMaxWidth()
      .clip(shape)
      .background(Palette.surface)
      .clickable(onClick = onOpen)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically,
  ) {
    Box(
      Modifier.size(64.dp).background(Palette.raised, RoundedCornerShape(16.dp)),
      Alignment.Center,
    ) {
      RouteShape(route.orEmpty(), recording.activity, 64.dp)
    }
    Column(Modifier.weight(1f)) {
      Text(
        nameOf(recording),
        color = Palette.text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleMedium,
      )
      Quiet(start)
      if (record != null) {
        Text(
          stringResource(R.string.record_of, nameOf(record)),
          color = Palette.accentText,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
    Column(horizontalAlignment = Alignment.End) {
      Row {
        Text(
          formatDistanceKm(recording.distanceM),
          Modifier.alignByBaseline(),
          color = Palette.text,
          style = Numbers.small,
        )
        Text(
          stringResource(R.string.km),
          Modifier.alignByBaseline().padding(start = 3.dp),
          color = Palette.textSecond,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
      Quiet(detail)
    }
  }
}

@Preview(name = "riwayat", widthDp = 412, heightDp = 1100)
@Composable
private fun HistoryPreview() = LopaTheme {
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
  MainScreen(ActivityType.RUN, onRecord = {}, first = Tab.HISTORY) {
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
      listOf(Effort("2026-12-30T05:24", RaceDistance.FIVE_KM, 1_560_000, 1)),
      WeekGoal(runM = 20_000),
      routeOf = { previewRoute },
    )
  }
}

@Preview(name = "riwayat kosong", widthDp = 412, heightDp = 915)
@Composable
private fun EmptyHistoryPreview() = LopaTheme {
  MainScreen(ActivityType.RUN, onRecord = {}, first = Tab.HISTORY) {
    HistoryScreen(emptyList(), LocalDate.of(2026, 12, 30))
  }
}
