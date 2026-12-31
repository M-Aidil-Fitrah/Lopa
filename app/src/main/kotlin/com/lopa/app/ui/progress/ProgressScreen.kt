package com.lopa.app.ui.progress

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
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
import com.lopa.app.format.formatPartOfMonth
import com.lopa.app.format.formatRecordDate
import com.lopa.app.format.formatRoundKm
import com.lopa.app.format.formatWholeKm
import com.lopa.app.progress.Badge
import com.lopa.app.progress.PaceTrend
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.TrendSpan
import com.lopa.app.progress.estimates
import com.lopa.app.progress.newRecord
import com.lopa.app.progress.paceTrend
import com.lopa.app.progress.progressOf
import com.lopa.app.progress.recapOf
import com.lopa.app.progress.recordsOf
import com.lopa.app.progress.yearsOf
import com.lopa.app.training.PLAN_WEEKS
import com.lopa.app.training.TrainingPlan
import com.lopa.app.ui.MainScreen
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.NAV_BAR_SPACE
import com.lopa.app.ui.parts.Segments
import com.lopa.app.ui.parts.Tab
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Composable
fun ProgressRoute(
  onOpen: (String) -> Unit,
  onGoal: (RaceDistance?) -> Unit,
  onTraining: () -> Unit,
  onRoutes: () -> Unit,
  onBadges: () -> Unit,
  onRecap: () -> Unit,
) {
  val app = LocalContext.current.applicationContext as LopaApp
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(null)
  val goals by app.goals.times.collectAsStateWithLifecycle(null)
  val plan by app.plans.plan.collectAsStateWithLifecycle(null)
  val regular by app.tracks.regular.collectAsStateWithLifecycle(emptyList())
  val own by app.routes.all.collectAsStateWithLifecycle(emptyList())
  var today by remember { mutableStateOf(LocalDate.now()) }
  LifecycleResumeEffect(Unit) {
    today = LocalDate.now()
    onPauseOrDispose {}
  }
  ProgressScreen(
    recordings ?: return,
    efforts ?: return,
    goals ?: return,
    today,
    System.currentTimeMillis(),
    plan,
    regular.size,
    regular.sumOf { it.tracks.size },
    own.size,
    rememberBadges(recordings).orEmpty(),
    onOpen,
    onGoal,
    onTraining,
    onRoutes,
    onBadges,
    onRecap,
  )
}

@Composable
private fun ProgressScreen(
  recordings: List<RecordingEntity>,
  efforts: List<Effort>,
  goals: List<TimeGoal>,
  today: LocalDate,
  nowMs: Long,
  plan: TrainingPlan? = null,
  regularRoutes: Int = 0,
  regularTimes: Int = 0,
  ownRoutes: Int = 0,
  badges: List<Badge> = emptyList(),
  onOpen: (String) -> Unit = {},
  onGoal: (RaceDistance?) -> Unit = {},
  onTraining: () -> Unit = {},
  onRoutes: () -> Unit = {},
  onBadges: () -> Unit = {},
  onRecap: () -> Unit = {},
) {
  val zone = ZoneId.systemDefault()
  var span by rememberSaveable { mutableStateOf(TrendSpan.EIGHT_WEEKS) }
  val trend =
    remember(recordings, span, today, zone) { paceTrend(recordings, span, today, zone) }
  val estimates = remember(efforts, recordings, nowMs) { estimates(efforts, recordings, nowMs) }
  val safe = WindowInsets.safeDrawing.asPaddingValues()
  val side = Modifier.padding(horizontal = 20.dp)
  LazyColumn(
    Modifier.fillMaxSize().background(Palette.ground),
    contentPadding =
      PaddingValues(
        top = safe.calculateTopPadding() + 12.dp,
        bottom = safe.calculateBottomPadding() + NAV_BAR_SPACE,
      ),
  ) {
    item {
      Text(
        stringResource(R.string.progress),
        side.semantics { heading() },
        color = Palette.text,
        style = MaterialTheme.typography.headlineMedium,
      )
    }
    if (recordings.none { it.activity == ActivityType.RUN }) {
      item { Nothing(side) }
    } else {
      item { Pace(trend, span, today, side) }
      if (trend.points.isNotEmpty()) item { PaceCurve(trend, span, today) }
      item { Spans(span, side.padding(top = 12.dp)) { span = it } }
    }
    goals.forEach { goal ->
      item(key = goal.distance.name) {
        Column(side.padding(top = 12.dp)) {
          GoalCard(progressOf(goal, efforts), today, zone) { onGoal(goal.distance) }
        }
      }
    }
    if (efforts.isNotEmpty()) {
      item { Records(efforts, today, zone, nowMs, side.padding(top = 12.dp), onOpen) }
      item { Estimates(estimates, side.padding(top = 12.dp)) }
    }
    item { NewGoal(side.padding(top = 12.dp)) { onGoal(null) } }
    item {
      Others(side.padding(top = 12.dp)) {
        Other(
          R.drawable.ic_flag,
          stringResource(R.string.training_plan),
          planText(plan, today),
          onTraining,
        )
        if (regularRoutes + ownRoutes > 0) {
          Other(
            R.drawable.ic_map,
            stringResource(if (regularRoutes > 0) R.string.regular_routes else R.string.routes),
            if (regularRoutes > 0) stringResource(R.string.routes_and_runs, regularRoutes, regularTimes)
            else stringResource(R.string.own_routes_count, ownRoutes),
            onRoutes,
          )
        }
        Other(R.drawable.ic_badge, stringResource(R.string.badges), badgesText(badges), onBadges)
        if (recordings.isNotEmpty()) {
          val recap = remember(recordings, zone) { recapOf(recordings, yearsOf(recordings, zone).last(), zone) }
          Other(
            R.drawable.ic_progress,
            stringResource(R.string.recap_of, recap.year),
            stringResource(R.string.km_in_a_year, formatWholeKm(recap.distanceM)),
            onRecap,
          )
        }
      }
    }
  }
}

@Composable
private fun Nothing(modifier: Modifier) {
  Column(
    modifier.fillMaxWidth().padding(vertical = 40.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterHorizontally,
  ) {
    Kilo(KiloPose.READY, Modifier.size(220.dp))
    Text(
      stringResource(R.string.no_runs),
      Modifier.padding(horizontal = 24.dp),
      color = Palette.textSecond,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

/** The pace now, and how it changed since the start of the chart. */
@Composable
private fun Pace(trend: PaceTrend, span: TrendSpan, today: LocalDate, modifier: Modifier) {
  val title =
    when {
      !trend.isCurrent -> R.string.pace_last
      span == TrendSpan.YEAR -> R.string.pace_this_month
      else -> R.string.pace_this_week
    }
  Column(modifier.fillMaxWidth().padding(top = 20.dp).semantics(mergeDescendants = true) {}) {
    Text(
      stringResource(title),
      color = Palette.textSecond,
      style = MaterialTheme.typography.titleLarge,
    )
    if (trend.points.isEmpty()) {
      Text(
        stringResource(R.string.no_runs_in_span),
        Modifier.padding(vertical = 24.dp),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyLarge,
      )
      return@Column
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(formatPace(trend.points.last().secPerKm), color = Palette.text, style = Numbers.large)
      Text(
        change(trend, today),
        Modifier.padding(top = 13.dp).width(220.dp),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyLarge,
      )
    }
  }
}

/** "/km, 32 detik lebih cepat dari awal November" */
@Composable
private fun change(trend: PaceTrend, today: LocalDate): String {
  if (trend.points.size < 2) return stringResource(R.string.per_km)
  val start = formatPartOfMonth(trend.points.first().from, today)
  return when {
    trend.gainSec > 0 -> stringResource(R.string.faster_than, trend.gainSec, start)
    trend.gainSec < 0 -> stringResource(R.string.slower_than, -trend.gainSec, start)
    else -> stringResource(R.string.same_as, start)
  }
}

@Composable
private fun Spans(span: TrendSpan, modifier: Modifier, onPick: (TrendSpan) -> Unit) {
  val names = listOf(R.string.eight_weeks, R.string.six_months, R.string.one_year)
  Segments(
    names.map { stringResource(it) },
    span.ordinal,
    { onPick(TrendSpan.entries[it]) },
    modifier.fillMaxWidth(),
    height = 50.dp,
  )
}

/** The other places to go from here, with what is there. */
@Composable
private fun Others(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
  Column(
    modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.surface)
      .padding(vertical = 8.dp),
    content = content,
  )
}

@Composable
private fun planText(plan: TrainingPlan?, today: LocalDate): String {
  val week = plan?.weekOn(today)
  return when {
    plan == null -> stringResource(R.string.no_plan)
    week != null -> stringResource(R.string.week_of, week, PLAN_WEEKS)
    today < plan.monday -> stringResource(R.string.starts_on, formatDay(plan.monday))
    else -> stringResource(R.string.plan_over)
  }
}

@Composable
private fun badgesText(badges: List<Badge>): String {
  val earned = badges.count { it.earnedAtMs != null }
  val near = badges.count { it.isNear }
  return if (near > 0) stringResource(R.string.badges_earned_and_near, earned, near)
  else stringResource(R.string.badges_earned, earned)
}

@Composable
private fun Other(@DrawableRes icon: Int, title: String, value: String, onOpen: () -> Unit) {
  Row(
    Modifier.fillMaxWidth()
      .clickable(role = Role.Button, onClick = onOpen)
      .heightIn(min = 68.dp)
      .padding(horizontal = 20.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(icon, 24.dp, Palette.accent)
    Column(Modifier.weight(1f)) {
      Text(title, color = Palette.text, style = MaterialTheme.typography.titleMedium)
      Text(value, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
    }
    LopaIcon(R.drawable.ic_chevron, 20.dp, Palette.textSecond)
  }
}

@Composable
private fun NewGoal(modifier: Modifier, onClick: () -> Unit) {
  Row(
    modifier
      .fillMaxWidth()
      .pressable(onClick = onClick, shape = RoundedCornerShape(24.dp))
      .background(Palette.raised)
      .heightIn(min = 72.dp)
      .padding(horizontal = 20.dp),
    Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
  ) {
    LopaIcon(R.drawable.ic_add)
    Text(
      stringResource(R.string.new_goal),
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
  }
}

@Composable
private fun Records(
  efforts: List<Effort>,
  today: LocalDate,
  zone: ZoneId,
  nowMs: Long,
  modifier: Modifier,
  onOpen: (String) -> Unit,
) {
  val records = remember(efforts) { recordsOf(efforts) }
  val new = remember(efforts, nowMs) { newRecord(efforts, nowMs) }
  Column(
    modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.surface)
      .padding(vertical = 8.dp)
  ) {
    Text(
      stringResource(R.string.records),
      Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    RaceDistance.entries.forEach { distance ->
      val record = records[distance]
      val open = if (record == null) Modifier else Modifier.clickable { onOpen(record.recordingId) }
      Row(
        open
          .fillMaxWidth()
          .heightIn(min = 64.dp)
          .padding(horizontal = 20.dp)
          .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(Modifier.width(92.dp)) {
          Text(
            formatRoundKm(distance.meters),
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
        Text(
          record?.let { formatRecordDate(it.startedAtMs, today, zone, stringResource(R.string.today_word)) }
            ?: stringResource(R.string.never),
          Modifier.weight(1f),
          color = Palette.textSecond,
          style = MaterialTheme.typography.bodyLarge,
        )
        if (record != null) {
          Text(
            formatDuration(record.movingMs),
            color = if (record == new) Palette.accentText else Palette.text,
            maxLines = 1,
            style = Numbers.medium,
          )
        }
      }
    }
  }
}

@Composable
private fun Estimates(estimates: Map<RaceDistance, Long>, modifier: Modifier) {
  Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    if (estimates.isNotEmpty()) {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        estimates.forEach { (distance, ms) ->
          Estimate(distance, ms, Modifier.weight(1f).heightIn(min = 104.dp))
        }
      }
    }
    Text(
      stringResource(if (estimates.isEmpty()) R.string.no_estimate else R.string.estimated_from),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/** "Perkiraan 10 km" with the time under it. */
@Composable
fun Estimate(
  distance: RaceDistance,
  ms: Long,
  modifier: Modifier = Modifier,
  side: Dp = 20.dp,
) {
  Column(
    modifier
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = side, vertical = 16.dp)
      .semantics(mergeDescendants = true) {},
    Arrangement.SpaceBetween,
  ) {
    Text(
      stringResource(R.string.estimate, nameOf(distance)),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
    Text(formatDuration(ms), color = Palette.text, maxLines = 1, style = Numbers.medium)
  }
}

@Preview(name = "progres", widthDp = 412, heightDp = 915)
@Composable
private fun ProgressPreview() = ProgressPreview(previewRuns)

@Preview(name = "progres panjang", widthDp = 412, heightDp = 1720)
@Composable
private fun LongProgressPreview() = ProgressPreview(previewRuns)

@Preview(name = "progres kosong", widthDp = 412, heightDp = 915)
@Composable
private fun EmptyProgressPreview() = ProgressPreview(emptyList(), emptyList(), emptyList())

@Preview(name = "progres satu lari", widthDp = 360, heightDp = 1500)
@Composable
private fun OneRunPreview() =
  ProgressPreview(previewRuns.takeLast(1), previewEfforts.takeLast(2))

@Composable
private fun ProgressPreview(
  runs: List<RecordingEntity>,
  efforts: List<Effort> = previewEfforts,
  goals: List<TimeGoal> = listOf(TimeGoal(RaceDistance.FIVE_KM, 1_500_000)),
) = LopaTheme {
  MainScreen(ActivityType.RUN, onRecord = {}, first = Tab.PROGRESS) {
    ProgressScreen(
      runs,
      efforts,
      goals,
      previewToday,
      previewRuns.last().startedAtMs,
      regularRoutes = 3,
      regularTimes = 28,
    )
  }
}

internal val previewToday = LocalDate.of(2026, 12, 30)

private fun previewStart(date: LocalDate) =
  date.atTime(5, 24).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** One run a week with the paces of the design. */
internal val previewRuns =
  listOf(358, 354, 357, 346, 343, 337, 335, 326).mapIndexed { week, pace ->
    RecordingEntity(
      id = "$week",
      activity = ActivityType.RUN,
      startedAtMs = previewStart(previewToday.minusWeeks(7L - week)),
      distanceM = 8_000.0,
      movingMs = pace * 8_000L,
      updatedAtMs = 0,
    )
  }

internal val previewEfforts =
  listOf(
    Effort("a", RaceDistance.ONE_KM, 280_000, previewStart(LocalDate.of(2026, 10, 4))),
    Effort("a", RaceDistance.FIVE_KM, 1_690_000, previewStart(LocalDate.of(2026, 10, 4))),
    Effort("b", RaceDistance.TEN_KM, 3_252_000, previewStart(LocalDate.of(2026, 12, 12))),
    Effort("7", RaceDistance.ONE_KM, 286_000, previewStart(previewToday)),
    Effort("7", RaceDistance.FIVE_KM, 1_560_000, previewStart(previewToday)),
  )
