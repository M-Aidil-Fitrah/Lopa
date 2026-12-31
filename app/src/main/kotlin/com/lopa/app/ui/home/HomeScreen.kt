package com.lopa.app.ui.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatHours
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatRoundKm
import com.lopa.app.format.formatRowDate
import com.lopa.app.format.formatShortKm
import com.lopa.app.format.monday
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.format.weekdays
import com.lopa.app.history.HistoryDay
import com.lopa.app.history.Week
import com.lopa.app.history.weekOf
import com.lopa.app.progress.GoalProgress
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.WeekGoal
import com.lopa.app.progress.estimates
import com.lopa.app.progress.newRecord
import com.lopa.app.progress.progressOf
import com.lopa.app.route.Padding
import com.lopa.app.route.RoutePoint
import com.lopa.app.training.TrainingPlan
import com.lopa.app.training.hardDone
import com.lopa.app.training.nextSession
import com.lopa.app.training.planWeek
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.MainScreen
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.map.RoutePicture
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.ActivitySwitch
import com.lopa.app.ui.parts.Figure
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.NAV_BAR_SPACE
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.icon
import com.lopa.app.ui.parts.label
import com.lopa.app.ui.recording.nameOf
import com.lopa.app.ui.recording.previewRoute
import com.lopa.app.ui.recording.rememberRoute
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import com.lopa.app.ui.tour.LocalTourPlaces
import com.lopa.app.ui.tour.Tour
import com.lopa.app.ui.tour.TourPlaces
import com.lopa.app.ui.tour.TourStop
import com.lopa.app.ui.tour.tourStop
import com.lopa.app.ui.training.NextSession
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.map

@Composable
fun HomeRoute(
  activity: ActivityType,
  onPick: (ActivityType) -> Unit,
  onOpen: (String) -> Unit,
  onOpenSettings: () -> Unit,
  onGoal: (RaceDistance?) -> Unit,
  onWeekGoal: () -> Unit,
  onTraining: () -> Unit,
) {
  val app = LocalContext.current.applicationContext as LopaApp
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(emptyList())
  val goals by app.goals.times.collectAsStateWithLifecycle(emptyList())
  val plan by app.plans.plan.collectAsStateWithLifecycle(null)
  val weekGoal by app.goals.week.collectAsStateWithLifecycle(WeekGoal())
  var today by remember { mutableStateOf(LocalDate.now()) }
  LifecycleResumeEffect(Unit) {
    today = LocalDate.now()
    onPauseOrDispose {}
  }
  HomeScreen(
    recordings,
    today,
    activity,
    efforts,
    goals.firstOrNull(),
    weekGoal,
    plan,
    onPick = onPick,
    onOpen = onOpen,
    onOpenSettings = onOpenSettings,
    onGoal = onGoal,
    onWeekGoal = onWeekGoal,
    onTraining = onTraining,
  )
}

@Composable
private fun HomeScreen(
  recordings: List<RecordingEntity>?,
  today: LocalDate,
  activity: ActivityType,
  efforts: List<Effort> = emptyList(),
  goal: TimeGoal? = null,
  weekGoal: WeekGoal = WeekGoal(),
  plan: TrainingPlan? = null,
  routeOf: @Composable (String) -> List<RoutePoint>? = { rememberRoute(it) },
  onPick: (ActivityType) -> Unit = {},
  onOpen: (String) -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onGoal: (RaceDistance?) -> Unit = {},
  onWeekGoal: () -> Unit = {},
  onTraining: () -> Unit = {},
) {
  val zone = ZoneId.systemDefault()
  val week =
    remember(recordings, today, weekGoal) { weekOf(recordings.orEmpty(), today, zone, weekGoal) }
  // The plan is about running, so it only shows among the runs.
  val plan = plan.takeIf { activity == ActivityType.RUN }
  val next =
    remember(plan, recordings, today) { plan?.let { nextSession(it, recordings.orEmpty(), today, zone) } }
  val training =
    remember(plan, recordings, today) {
      plan
        ?.let { planWeek(it, recordings.orEmpty(), today, zone) }
        ?.takeIf { it.isNotEmpty() }
        ?.let(::hardDone)
    }
  Column(
    Modifier.fillMaxSize()
      .background(Palette.ground)
      .verticalScroll(rememberScrollState())
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(bottom = NAV_BAR_SPACE)
  ) {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
      Arrangement.SpaceBetween,
      Alignment.CenterVertically,
    ) {
      Text(stringResource(R.string.brand), color = Palette.text, style = Numbers.brand)
      ActivitySwitch(activity, onPick, Modifier.width(192.dp).tourStop(TourStop.ACTIVITY))
      RoundButton(R.drawable.ic_settings, stringResource(R.string.settings), onOpenSettings)
    }
    Column(
      Modifier.tourStop(TourStop.WEEK)
        .clickable(
          interactionSource = null,
          indication = null,
          onClickLabel = stringResource(R.string.set_week_goal),
          onClick = onWeekGoal,
        )
    ) {
      WeekArcs(week, activity, training)
      Legend(week, activity, training)
    }
    Days(week.days, today)
    if (next != null) {
      NextSession(next, today, Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp), onTraining)
    }
    val latest = recordings?.firstOrNull()
    if (latest != null) Latest(latest, today, zone, routeOf(latest.id)) { onOpen(latest.id) }
    else if (recordings != null) NothingYet()
    if (activity == ActivityType.RUN && recordings != null) {
      val nowMs = remember(today, efforts) { System.currentTimeMillis() }
      ProgressCards(
        record = remember(efforts, nowMs) { newRecord(efforts, nowMs) },
        estimateMs =
          remember(efforts, recordings, nowMs) {
            estimates(efforts, recordings, nowMs)[RaceDistance.TEN_KM]
          },
        goal = remember(goal, efforts) { goal?.let { progressOf(it, efforts) } },
        onOpen = onOpen,
        onGoal = onGoal,
      )
    }
  }
}

@Composable
private fun Legend(week: Week, activity: ActivityType, training: Pair<Int, Int>?) {
  val other = if (activity == ActivityType.RUN) ActivityType.WALK else ActivityType.RUN
  val otherKm = formatShortKm(week.now.distanceM(other))
  val otherGoal = week.goalM(other)
  val timeGoal = week.goal.movingMs
  Row(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
    Arrangement.spacedBy(12.dp),
  ) {
    LegendItem(
      other.color,
      stringResource(other.label),
      if (otherGoal == null) stringResource(R.string.kilometres, otherKm)
      else stringResource(R.string.km_of_goal, otherKm, formatRoundKm(otherGoal.toDouble())),
      Modifier.weight(1f),
    )
    LegendItem(
      Palette.amber,
      stringResource(R.string.time),
      if (timeGoal == null) hoursAndMinutes(week.now.movingMs)
      else stringResource(R.string.time_of_goal, formatHours(week.now.movingMs), formatHours(timeGoal)),
      Modifier.weight(1f),
    )
    LegendItem(
      Palette.red,
      stringResource(if (training == null) R.string.active_days else R.string.training),
      if (training == null) stringResource(R.string.days_of_seven, week.activeDays)
      else stringResource(R.string.done_of, training.first, training.second),
      Modifier.weight(1f),
    )
  }
}

@Composable
private fun LegendItem(color: Color, label: String, value: String, modifier: Modifier) {
  Column(modifier.semantics(mergeDescendants = true) {}) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Spacer(Modifier.size(8.dp).background(color, CircleShape))
      Text(label, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
    }
    Text(value, color = Palette.text, style = MaterialTheme.typography.titleMedium)
  }
}

@Composable
private fun hoursAndMinutes(ms: Long): String {
  val minutes = (ms / 60_000).toInt()
  return if (minutes < 60) stringResource(R.string.minutes, minutes)
  else stringResource(R.string.hours_and_minutes, minutes / 60, minutes % 60)
}

@Composable
private fun Days(days: List<HistoryDay>, today: LocalDate) {
  Row(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 28.dp),
    Arrangement.spacedBy(8.dp),
  ) {
    days.forEachIndexed { index, day ->
      val km = stringResource(R.string.kilometres, formatDistanceKm(day.distanceM))
      val description = "${formatDay(day.date)}, $km"
      Column(
        Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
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
private fun Bar(day: HistoryDay, delayMs: Int) {
  val activity = day.activity
  val full = if (activity == null) 0.dp else (TRACK * day.share).coerceAtLeast(32.dp)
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
    if (activity != null) {
      Box(
        Modifier.fillMaxWidth()
          .height(height)
          .background(activity.color, RoundedCornerShape(12.dp)),
        if (full > 40.dp) Alignment.TopCenter else Alignment.Center,
      ) {
        if (full > 40.dp) {
          Text(
            formatShortKm(day.distanceM),
            Modifier.padding(top = 8.dp),
            color = Palette.onBright,
            maxLines = 1,
            style = MaterialTheme.typography.titleMedium,
          )
        } else {
          LopaIcon(activity.icon, 16.dp, Palette.onBright)
        }
      }
    }
  }
}

private val TRACK = 88.dp

@Composable
private fun Latest(
  recording: RecordingEntity,
  today: LocalDate,
  zone: ZoneId,
  route: List<RoutePoint>?,
  onOpen: () -> Unit,
) {
  Column(
    Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp),
    Arrangement.spacedBy(12.dp),
  ) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
      Text(
        nameOf(recording),
        Modifier.weight(1f).alignByBaseline(),
        color = Palette.text,
        maxLines = 1,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        formatRowDate(recording.startedAtMs, today, zone, stringResource(R.string.today)),
        Modifier.alignByBaseline(),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    Column(
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(28.dp))
        .background(Palette.surface)
        .clickable(onClick = onOpen)
    ) {
      if (!route.isNullOrEmpty()) {
        Box {
          RoutePicture(
            route,
            recording.activity,
            Modifier.fillMaxWidth().height(200.dp),
            Padding(top = 32f, side = 40f, bottom = 32f),
          )
          MapCredit(Modifier.align(Alignment.BottomEnd).padding(horizontal = 12.dp, vertical = 6.dp))
        }
      }
      Row(Modifier.fillMaxWidth().padding(16.dp)) {
        val pace = formatPace(paceSecPerKm(recording.distanceM, recording.movingMs))
        val one = Modifier.weight(1f)
        Figure(
          stringResource(R.string.distance),
          formatDistanceKm(recording.distanceM),
          one,
          stringResource(R.string.km),
          Numbers.small,
        )
        Figure(
          stringResource(R.string.time),
          formatDuration(recording.movingMs),
          one,
          style = Numbers.small,
        )
        Figure(
          stringResource(R.string.pace),
          pace,
          one,
          stringResource(R.string.per_km),
          Numbers.small,
        )
      }
    }
  }
}

@Composable
private fun NothingYet() {
  Row(
    Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp)
      .fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.surface)
      .padding(start = 20.dp, end = 8.dp, top = 12.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f).padding(bottom = 12.dp), Arrangement.spacedBy(4.dp)) {
      Text(
        stringResource(R.string.first_recording),
        color = Palette.text,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        stringResource(R.string.first_recording_detail),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    Kilo(KiloPose.READY, Modifier.size(120.dp))
  }
}

@Preview(name = "beranda", widthDp = 412, heightDp = 915)
@Composable
private fun HomePreview() = LopaTheme {
  MainScreen(ActivityType.RUN, onRecord = {}) {
    HomeScreen(
      previewRecordings,
      previewToday,
      ActivityType.RUN,
      weekGoal = WeekGoal(20_000, 6_000, 9_000_000),
      plan =
        TrainingPlan(
          RaceDistance.FIVE_KM,
          1_500_000,
          1_560_000,
          previewToday.minusWeeks(2).monday().toEpochDay(),
          7_000,
        ),
      routeOf = { previewRoute },
    )
  }
}

@Preview(name = "beranda kartu", widthDp = 412, heightDp = 420)
@Composable
private fun CardsPreview() = LopaTheme {
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    ProgressCards(
      Effort("7", RaceDistance.FIVE_KM, 1_560_000, 2),
      3_238_000,
      GoalProgress(
        TimeGoal(RaceDistance.FIVE_KM, 1_500_000),
        Effort("a", RaceDistance.FIVE_KM, 1_690_000, 1),
        Effort("7", RaceDistance.FIVE_KM, 1_560_000, 2),
      ),
      onOpen = {},
      onGoal = {},
    )
  }
}

@Preview(name = "beranda jalan", widthDp = 412, heightDp = 1100)
@Composable
private fun WalkHomePreview() = LopaTheme {
  MainScreen(ActivityType.WALK, onRecord = {}) {
    HomeScreen(previewRecordings, previewToday, ActivityType.WALK, routeOf = { previewRoute })
  }
}

@Preview(name = "beranda kosong", widthDp = 412, heightDp = 915)
@Composable
private fun EmptyHomePreview() = LopaTheme {
  MainScreen(ActivityType.RUN, onRecord = {}) {
    HomeScreen(emptyList(), previewToday, ActivityType.RUN)
  }
}

@Composable
private fun TourPreview(stop: TourStop) = LopaTheme {
  val places = remember { TourPlaces() }
  CompositionLocalProvider(LocalTourPlaces provides places) {
    MainScreen(ActivityType.RUN, onRecord = {}) {
      HomeScreen(emptyList(), previewToday, ActivityType.RUN)
    }
  }
  Tour(places, stop) {}
}

@Preview(name = "tutor 1", widthDp = 412, heightDp = 915)
@Composable
private fun TourActivityPreview() = TourPreview(TourStop.ACTIVITY)

@Preview(name = "tutor 2", widthDp = 412, heightDp = 915)
@Composable
private fun TourWeekPreview() = TourPreview(TourStop.WEEK)

@Preview(name = "tutor 3", widthDp = 412, heightDp = 915)
@Composable
private fun TourRecordPreview() = TourPreview(TourStop.RECORD)

@Preview(name = "tutor 4", widthDp = 360, heightDp = 640)
@Composable
private fun TourProgressPreview() = TourPreview(TourStop.PROGRESS)

@Preview(name = "tutor 2 pendek", widthDp = 360, heightDp = 640)
@Composable
private fun TourWeekShortPreview() = TourPreview(TourStop.WEEK)

private val previewToday = LocalDate.of(2026, 12, 30)

private val previewRecordings =
  listOf(
      Triple(30, 8_020.0, ActivityType.RUN),
      Triple(29, 3_100.0, ActivityType.WALK),
      Triple(28, 5_400.0, ActivityType.RUN),
      Triple(24, 9_800.0, ActivityType.RUN),
      Triple(22, 10_200.0, ActivityType.RUN),
      Triple(21, 6_000.0, ActivityType.WALK),
    )
    .map { (day, meters, activity) ->
      val start = previewToday.withDayOfMonth(day).atTime(5, 24).atZone(ZoneId.systemDefault())
      val ms = (meters * if (activity == ActivityType.RUN) .32 else .72).toLong() * 1_000
      RecordingEntity(
        id = "$day",
        activity = activity,
        startedAtMs = start.toInstant().toEpochMilli(),
        distanceM = meters,
        movingMs = ms,
        updatedAtMs = 0,
      )
    }
