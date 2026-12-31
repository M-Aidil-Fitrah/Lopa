package com.lopa.app.ui.training

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatShortKm
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.format.weekdays
import com.lopa.app.progress.TimeGoal
import com.lopa.app.training.DayStatus
import com.lopa.app.training.PLAN_WEEKS
import com.lopa.app.training.PlannedDay
import com.lopa.app.training.Session
import com.lopa.app.training.SessionKind
import com.lopa.app.training.TrainingPlan
import com.lopa.app.training.planFor
import com.lopa.app.training.planWeek
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.Pill
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.progress.nameOf
import com.lopa.app.ui.progress.previewEfforts
import com.lopa.app.ui.progress.previewRuns
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.color
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun PlanRoute(
  onStart: (Session) -> Unit,
  onOpen: (String) -> Unit,
  onGoal: () -> Unit,
  onBack: () -> Unit,
) {
  val app = LocalContext.current.applicationContext as LopaApp
  val plan by remember { app.plans.plan.map { listOf(it) } }.collectAsStateWithLifecycle(null)
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(null)
  val goals by app.goals.times.collectAsStateWithLifecycle(null)
  var today by remember { mutableStateOf(LocalDate.now()) }
  LifecycleResumeEffect(Unit) {
    today = LocalDate.now()
    onPauseOrDispose {}
  }
  val current = (plan ?: return).single()
  val all = recordings ?: return
  if (current == null) {
    NewPlan(
      goals ?: return,
      efforts ?: return,
      all,
      today,
      onBegin = { app.scope.launch { app.plans.start(it) } },
      onGoal = onGoal,
      onBack = onBack,
    )
  } else {
    PlanScreen(
      current,
      all,
      today,
      onStart = onStart,
      onOpen = onOpen,
      onStop = { app.scope.launch { app.plans.stop() } },
      onBack = onBack,
    )
  }
}

/** Shows what a plan would look like before it begins. */
@Composable
private fun NewPlan(
  goals: List<TimeGoal>,
  efforts: List<Effort>,
  recordings: List<RecordingEntity>,
  today: LocalDate,
  onBegin: (TrainingPlan) -> Unit = {},
  onGoal: () -> Unit = {},
  onBack: () -> Unit = {},
) {
  val zone = ZoneId.systemDefault()
  var picked by rememberSaveable { mutableStateOf(goals.firstOrNull()?.distance) }
  val goal = goals.find { it.distance == picked } ?: goals.firstOrNull()
  val plan =
    remember(goal, efforts, recordings, today) {
      goal?.let { planFor(it, efforts, recordings, today, zone) }
    }
  SetUp(
    stringResource(R.string.training_plan),
    stringResource(if (plan == null) R.string.new_goal else R.string.begin_plan),
    { if (plan == null) onGoal() else onBegin(plan) },
    onBack,
  ) {
    if (plan == null) {
      Kilo(KiloPose.READY, Modifier.align(Alignment.CenterHorizontally).padding(top = 48.dp).size(220.dp))
      Text(
        stringResource(R.string.plan_needs_goal),
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        color = Palette.textSecond,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
      )
      return@SetUp
    }
    PlanCard(plan, stringResource(R.string.starts_on, formatDay(plan.monday)), 0)
    if (goals.size > 1) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        goals.forEach { Pill(nameOf(it.distance), it == goal) { picked = it.distance } }
      }
    }
    Text(
      stringResource(R.string.plan_explained),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
    WeekTitle(stringResource(R.string.first_week))
    val days = planWeek(plan, emptyList(), plan.monday, zone, 1)
    Column(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
      days.forEach { DayRow(it.copy(status = DayStatus.AHEAD)) }
    }
  }
}

@Composable
private fun PlanScreen(
  plan: TrainingPlan,
  recordings: List<RecordingEntity>,
  today: LocalDate,
  onStart: (Session) -> Unit = {},
  onOpen: (String) -> Unit = {},
  onStop: () -> Unit = {},
  onBack: () -> Unit = {},
) {
  val zone = ZoneId.systemDefault()
  val now = plan.weekOn(today)
  val over = now == null && today > plan.monday
  var shown by rememberSaveable(now) { mutableIntStateOf(now ?: if (over) PLAN_WEEKS else 1) }
  var confirming by rememberSaveable { mutableStateOf(false) }
  val days =
    remember(plan, recordings, today, shown) { planWeek(plan, recordings, today, zone, shown) }
  val safe = WindowInsets.navigationBars.asPaddingValues()
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    ScreenTitle(R.drawable.ic_back, stringResource(R.string.back), stringResource(R.string.training_plan), onBack) {
      TextLink(stringResource(if (over) R.string.finish_plan else R.string.stop_plan), { confirming = true })
    }
    LazyColumn(
      Modifier.weight(1f),
      contentPadding =
        PaddingValues(
          start = 20.dp,
          end = 20.dp,
          top = 8.dp,
          bottom = safe.calculateBottomPadding() + 24.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item {
        val record = formatDuration(plan.recordMs)
        val line =
          when {
            now != null -> stringResource(R.string.week_and_record, now, PLAN_WEEKS, record)
            over -> stringResource(R.string.plan_over)
            else -> stringResource(R.string.starts_on, formatDay(plan.monday))
          }
        PlanCard(plan, line, now ?: if (over) PLAN_WEEKS else 0) { shown = it }
      }
      item {
        WeekTitle(
          if (shown == now) stringResource(R.string.this_week)
          else stringResource(R.string.week_number, shown),
          Modifier.padding(top = 16.dp, bottom = 4.dp),
        )
      }
      items(days, key = { it.date.toEpochDay() }) { day ->
        DayRow(day, onStart = { onStart(day.session) }, onOpen = onOpen)
      }
    }
  }
  if (confirming) {
    Confirm(
      title = stringResource(R.string.stop_plan_question),
      text = R.string.stop_plan_warning,
      action = R.string.stop_plan,
      onDismiss = { confirming = false },
      onConfirm = onStop,
    )
  }
}

@Composable
private fun WeekTitle(text: String, modifier: Modifier = Modifier) {
  Text(
    text,
    modifier.semantics { heading() },
    color = Palette.text,
    style = MaterialTheme.typography.titleLarge,
  )
}

/** The time to reach, with a bar for every week. A tap on a bar shows that week. */
@Composable
private fun PlanCard(plan: TrainingPlan, line: String, week: Int, onWeek: ((Int) -> Unit)? = null) {
  Box(
    Modifier.fillMaxWidth()
      .height(212.dp)
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.red)
      .drawBehind {
        val centre = Offset(size.width - 12.dp.toPx(), size.height + 12.dp.toPx())
        for (lane in 0..3) {
          drawCircle(
            Palette.redDark.copy(alpha = .3f),
            (164 - 34 * lane).dp.toPx(),
            centre,
            style = Stroke(17.dp.toPx()),
          )
        }
      }
  ) {
    Kilo(
      KiloPose.RUNNING,
      Modifier.align(Alignment.TopEnd).padding(end = 6.dp).size(132.dp),
    )
    Column(Modifier.padding(start = 20.dp, top = 20.dp)) {
      Text(
        stringResource(R.string.distance_under, nameOf(plan.distance)),
        color = Palette.onBright,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(formatDuration(plan.goalMs), color = Palette.onBright, style = Numbers.large)
      Text(line, color = Palette.onBright, style = MaterialTheme.typography.bodyLarge)
    }
    Row(
      Modifier.align(Alignment.BottomCenter).padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
      Arrangement.spacedBy(0.dp),
    ) {
      for (number in 1..PLAN_WEEKS) {
        val description = stringResource(R.string.week_number, number)
        val tap =
          if (onWeek == null) Modifier
          else
            Modifier.clickable(
              interactionSource = null,
              indication = null,
              role = Role.Button,
              onClickLabel = description,
            ) {
              onWeek(number)
            }
        Box(
          Modifier.weight(1f)
            .then(tap)
            .height(40.dp)
            .padding(horizontal = 2.dp)
            .semantics { contentDescription = description },
          Alignment.Center,
        ) {
          Spacer(
            Modifier.fillMaxWidth()
              .height(12.dp)
              .background(
                Palette.onBright.copy(alpha = if (number <= week) 1f else .24f),
                RoundedCornerShape(4.dp),
              )
          )
        }
      }
    }
  }
}

@Composable
private fun DayRow(day: PlannedDay, onStart: () -> Unit = {}, onOpen: (String) -> Unit = {}) {
  val session = day.session
  val today = day.status == DayStatus.TODAY
  val faint = day.status == DayStatus.MISSED
  val recording = day.recording
  Row(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(22.dp))
      .background(if (today) Palette.raised else Palette.surface)
      .clickable(enabled = recording != null) { recording?.let { onOpen(it.id) } }
      .band(if (faint) Palette.lane else session.kind.color)
      .heightIn(min = 84.dp)
      .padding(start = 28.dp, end = 16.dp)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.width(56.dp)) {
      Text(
        weekdays[day.date.dayOfWeek.ordinal],
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
      Text(
        "${day.date.dayOfMonth}",
        color = if (faint) Palette.textFaint else Palette.text,
        style = Numbers.small,
      )
    }
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
      Text(
        stringResource(session.kind.title),
        color = if (faint) Palette.textFaint else Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        when {
          faint -> stringResource(R.string.missed)
          recording != null -> resultOf(recording)
          else -> detailOf(session)
        },
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    if (day.status == DayStatus.DONE && recording != null) {
      Box(Modifier.size(32.dp).background(recording.activity.color, CircleShape), Alignment.Center) {
        LopaIcon(R.drawable.ic_check, 18.dp, Palette.onBright)
      }
    } else if (today && session.kind != SessionKind.REST) {
      val color = if (session.kind == SessionKind.WALK) Palette.walk else Palette.run
      Box(
        Modifier.pressable(onClick = onStart, shape = CircleShape)
          .background(color)
          .heightIn(min = 44.dp)
          .padding(horizontal = 18.dp),
        Alignment.Center,
      ) {
        Text(
          stringResource(R.string.start),
          color = Palette.onBright,
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
  }
}

/** "5,4 km, 5:58" for a run and "3,1 km, 37 menit" for a walk. */
@Composable
private fun resultOf(recording: RecordingEntity): String {
  val km = stringResource(R.string.kilometres, formatShortKm(recording.distanceM))
  val rest =
    if (recording.activity == ActivityType.RUN) {
      formatPace(paceSecPerKm(recording.distanceM, recording.movingMs))
    } else {
      stringResource(R.string.minutes, (recording.movingMs / 60_000).toInt())
    }
  return "$km, $rest"
}

private val previewPlan =
  TrainingPlan(RaceDistance.FIVE_KM, 1_500_000, 1_560_000, LocalDate.of(2026, 12, 14).toEpochDay(), 7_000)

private fun previewDone(day: Int, activity: ActivityType, meters: Double, pace: Int) =
  RecordingEntity(
    "$day",
    activity,
    LocalDate.of(2026, 12, day).atTime(6, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
    distanceM = meters,
    movingMs = (meters * pace).toLong(),
    updatedAtMs = 0,
  )

@Preview(name = "rencana latihan", widthDp = 412, heightDp = 1060)
@Composable
private fun PlanPreview() = LopaTheme {
  PlanScreen(
    previewPlan,
    listOf(
      previewDone(28, ActivityType.RUN, 5_400.0, 358),
      previewDone(29, ActivityType.WALK, 3_100.0, 716),
      previewDone(30, ActivityType.RUN, 8_020.0, 320),
    ),
    LocalDate.of(2027, 1, 1),
  )
}

@Preview(name = "rencana terlewat", widthDp = 375, heightDp = 834)
@Composable
private fun MissedPreview() = LopaTheme {
  PlanScreen(previewPlan, emptyList(), LocalDate.of(2026, 12, 31))
}

@Preview(name = "rencana baru", widthDp = 412, heightDp = 915)
@Composable
private fun NewPlanPreview() = LopaTheme {
  NewPlan(
    listOf(TimeGoal(RaceDistance.FIVE_KM, 1_500_000), TimeGoal(RaceDistance.TEN_KM, 3_300_000)),
    previewEfforts,
    previewRuns,
    LocalDate.of(2026, 12, 31),
  )
}

@Preview(name = "rencana tanpa target", widthDp = 412, heightDp = 915)
@Composable
private fun NoGoalPreview() = LopaTheme {
  NewPlan(emptyList(), emptyList(), emptyList(), LocalDate.of(2026, 12, 31))
}
