package com.lopa.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.monday
import com.lopa.app.history.date
import com.lopa.app.history.weekOf
import com.lopa.app.permission.Missing
import com.lopa.app.progress.GoalProgress
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.WeekGoal
import com.lopa.app.progress.estimates
import com.lopa.app.progress.newRecord
import com.lopa.app.progress.progressOf
import com.lopa.app.route.RoutePoint
import com.lopa.app.steps.DEFAULT_STEP_GOAL
import com.lopa.app.steps.StepDay
import com.lopa.app.steps.WalkDay
import com.lopa.app.steps.walkDay
import com.lopa.app.training.TrainingPlan
import com.lopa.app.training.hardDone
import com.lopa.app.training.nextSession
import com.lopa.app.training.planWeek
import com.lopa.app.ui.MainScreen
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.ActivitySwitch
import com.lopa.app.ui.parts.NAV_BAR_SPACE
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.record.rememberFixer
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
import com.lopa.app.weather.BestHour
import com.lopa.app.weather.Rain
import com.lopa.app.weather.bestHour
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun HomeRoute(
  activity: ActivityType,
  onPick: (ActivityType) -> Unit,
  onOpen: (String) -> Unit,
  onOpenSettings: () -> Unit,
  onGoal: (RaceDistance?) -> Unit,
  onWeekGoal: () -> Unit,
  onDayGoal: () -> Unit,
  onTraining: () -> Unit,
) {
  val app = LocalContext.current.applicationContext as LopaApp
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(emptyList())
  val goals by app.goals.times.collectAsStateWithLifecycle(emptyList())
  val plan by app.plans.plan.collectAsStateWithLifecycle(null)
  val weekGoal by app.goals.week.collectAsStateWithLifecycle(WeekGoal())
  var today by remember { mutableStateOf(LocalDate.now()) }
  val steps = app.dailySteps
  var mayCount by remember { mutableStateOf(steps.source.isAllowed()) }
  LifecycleResumeEffect(Unit) {
    today = LocalDate.now()
    mayCount = steps.source.isAllowed()
    app.scope.launch { app.refreshWeather() }
    onPauseOrDispose {}
  }
  val counted by steps.days.days.collectAsStateWithLifecycle(emptyMap())
  val dayGoal by steps.days.goal.collectAsStateWithLifecycle(DEFAULT_STEP_GOAL)
  val forecast by app.weather.hours.collectAsStateWithLifecycle()
  val reminder by app.settings.moveReminder.on.collectAsStateWithLifecycle()
  val owner = LocalLifecycleOwner.current
  LaunchedEffect(mayCount, owner) {
    if (mayCount) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { steps.follow() }
  }
  val fix = rememberFixer()
  val walking =
    remember(counted, recordings, today, dayGoal) {
      if (!steps.source.isAvailable) null
      else walkDay(counted, recordings.orEmpty(), today, dayGoal, ZoneId.systemDefault())
    }
  HomeScreen(
    recordings,
    today,
    activity,
    efforts,
    goals.firstOrNull(),
    weekGoal,
    plan,
    walking,
    mayCount,
    reminder,
    bestOn = { bestHour(forecast, it, ZoneId.systemDefault(), Instant.now()) },
    onPick = onPick,
    onOpen = onOpen,
    onOpenSettings = onOpenSettings,
    onGoal = onGoal,
    onWeekGoal = onWeekGoal,
    onDayGoal = onDayGoal,
    onTraining = onTraining,
    onCountSteps = { fix(Missing.STEPS) },
    onReminder = {
      app.settings.moveReminder.set(it)
      if (it && !NotificationManagerCompat.from(app).areNotificationsEnabled()) {
        fix(Missing.NOTIFICATIONS)
      }
    },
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
  walking: WalkDay? = null,
  mayCount: Boolean = true,
  reminder: Boolean = false,
  bestOn: (LocalDate) -> BestHour? = { null },
  routeOf: @Composable (String) -> List<RoutePoint>? = { rememberRoute(it) },
  onPick: (ActivityType) -> Unit = {},
  onOpen: (String) -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onGoal: (RaceDistance?) -> Unit = {},
  onWeekGoal: () -> Unit = {},
  onDayGoal: () -> Unit = {},
  onTraining: () -> Unit = {},
  onCountSteps: () -> Unit = {},
  onReminder: (Boolean) -> Unit = {},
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
    val day = walking.takeIf { activity == ActivityType.WALK }
    val nothingYet = recordings?.isEmpty() == true
    val track = if (day == null) weekTrack(week, activity, training, nothingYet) else dayTrack(day)
    Column(
      Modifier.tourStop(TourStop.WEEK)
        .clickable(
          interactionSource = null,
          indication = null,
          onClickLabel =
            stringResource(if (day == null) R.string.set_week_goal else R.string.set_day_goal),
          onClick = if (day == null) onWeekGoal else onDayGoal,
        )
    ) {
      TrackArcs(track, activity)
      Legend(track)
    }
    Days(if (day == null) distanceBars(week.days) else stepBars(day), today)
    val card = Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp)
    val best =
      if (next != null) bestOn(next.date)
      else {
        // Whoever was out today wants to know about tomorrow.
        val rested = recordings?.none { it.date(zone) == today } == true
        BestDay.of(today, rested, bestOn)?.also { BestHourCard(it, card) }?.hour
      }
    if (next != null) NextSession(next, today, best, card, onTraining)
    if (best != null) WeatherCredit()
    if (day != null && !mayCount) CountStepsCard(onCountSteps)
    val latest = recordings?.firstOrNull { it.activity == activity } ?: recordings?.firstOrNull()
    if (latest != null) Latest(latest, today, zone, routeOf(latest.id)) { onOpen(latest.id) }
    else if (recordings != null) NothingYet()
    if (day != null && mayCount) {
      HoursCard(day)
      MoveCard(reminder, onReminder)
    }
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
private fun NothingYet() {
  Column(
    Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp)
      .fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.surface)
      .padding(horizontal = 20.dp, vertical = 24.dp),
    Arrangement.spacedBy(4.dp),
  ) {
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
      bestOn = { BestHour(LocalTime.of(5, 30), 24, Rain.DRY) },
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

@Preview(name = "beranda jalan", widthDp = 412, heightDp = 1640)
@Composable
private fun WalkHomePreview() = LopaTheme {
  HomeScreen(
    previewRecordings,
    previewToday,
    ActivityType.WALK,
    walking = previewWalking(12_000),
    reminder = true,
    bestOn = { BestHour(LocalTime.of(5, 0), 23, Rain.MAYBE) },
    routeOf = { previewRoute },
  )
}

@Preview(name = "beranda jalan tanpa izin", widthDp = 412, heightDp = 1200)
@Composable
private fun WalkHomeAskingPreview() = LopaTheme {
  HomeScreen(
    previewRecordings.filter { it.activity == ActivityType.WALK },
    previewToday,
    ActivityType.WALK,
    walking = previewWalking(8_000).copy(steps = 0, distanceM = 0.0, activeMin = 0, streak = 0),
    mayCount = false,
    routeOf = { null },
  )
}

private fun previewWalking(goal: Int): WalkDay {
  val hours = List(24) { hour -> mapOf(5 to 7_190, 6 to 160, 7 to 120, 9 to 220, 10 to 90, 12 to 640, 13 to 100, 15 to 190, 16 to 420, 17 to 180)[hour] ?: 0 }
  val days =
    (1L..5L).associate { previewToday.minusDays(it) to StepDay(List(24) { h -> if (h == 9) 12_400 else 0 }, goal = goal) } +
      (previewToday to StepDay(hours, activeSec = 64 * 60))
  return walkDay(days, previewRecordings, previewToday, goal, ZoneId.systemDefault())
}

@Preview(name = "beranda kosong", widthDp = 412, heightDp = 915)
@Composable
private fun EmptyHomePreview() = LopaTheme {
  MainScreen(ActivityType.RUN, onRecord = {}) {
    HomeScreen(
      emptyList(),
      previewToday,
      ActivityType.RUN,
      weekGoal = WeekGoal(20_000, 6_000, 9_000_000),
    )
  }
}

@Composable
private fun TourPreview(stop: TourStop) = LopaTheme {
  val places = remember { TourPlaces() }
  CompositionLocalProvider(LocalTourPlaces provides places) {
    MainScreen(ActivityType.RUN, onRecord = {}) {
      HomeScreen(
        emptyList(),
        previewToday,
        ActivityType.RUN,
        weekGoal = WeekGoal(20_000, 6_000, 9_000_000),
      )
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
        endedAtMs = start.toInstant().toEpochMilli() + ms,
        movingMs = ms,
        steps = (meters * if (activity == ActivityType.RUN) .895 else 1.384).toInt(),
        updatedAtMs = 0,
      )
    }
