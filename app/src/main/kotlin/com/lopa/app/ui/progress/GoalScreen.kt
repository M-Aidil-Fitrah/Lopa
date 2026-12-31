package com.lopa.app.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatHours
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatShortKm
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.history.WeekTotals
import com.lopa.app.history.weekOf
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.WeekGoal
import com.lopa.app.progress.recordsOf
import com.lopa.app.progress.suggestedMs
import com.lopa.app.progress.weekKilometres
import com.lopa.app.progress.weekMinutes
import com.lopa.app.progress.wheels
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.Pill
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.Segments
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.parts.WHEELS_INSET
import com.lopa.app.ui.parts.Wheel
import com.lopa.app.ui.parts.Wheels
import com.lopa.app.ui.theme.DarkColors
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Sets a time over a distance, or what to reach every week. */
@Composable
fun GoalRoute(distance: RaceDistance?, weekly: Boolean, onClose: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(null)
  val goals by app.goals.times.collectAsStateWithLifecycle(null)
  val week by app.goals.week.collectAsStateWithLifecycle(null)
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  // Saving goes on after this screen has closed.
  fun save(change: suspend () -> Unit) {
    app.scope.launch { change() }
    onClose()
  }
  GoalScreen(
    efforts ?: return,
    goals ?: return,
    week ?: return,
    lastWeek(recordings ?: return),
    distance,
    weekly,
    onSaveTime = { save { app.goals.set(it) } },
    onSaveWeek = { save { app.goals.set(it) } },
    onRemove = { save { app.goals.remove(it) } },
    onClose = onClose,
  )
}

private fun lastWeek(recordings: List<RecordingEntity>): WeekTotals =
  weekOf(recordings, LocalDate.now(), ZoneId.systemDefault()).before

@Composable
private fun GoalScreen(
  efforts: List<Effort>,
  goals: List<TimeGoal>,
  week: WeekGoal,
  lastWeek: WeekTotals,
  distance: RaceDistance?,
  weekly: Boolean,
  onSaveTime: (TimeGoal) -> Unit = {},
  onSaveWeek: (WeekGoal) -> Unit = {},
  onRemove: (TimeGoal) -> Unit = {},
  onClose: () -> Unit = {},
) {
  var perWeek by rememberSaveable { mutableStateOf(weekly) }
  var picked by rememberSaveable { mutableStateOf(distance ?: firstWithout(goals)) }
  val goal = goals.find { it.distance == picked }
  val editing = if (perWeek) week != WeekGoal() else goal != null
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding()) {
    ScreenTitle(
      R.drawable.ic_close,
      stringResource(R.string.close),
      stringResource(if (editing) R.string.edit_goal else R.string.new_goal),
      onClose,
    ) {
      if (!perWeek && goal != null) TextLink(stringResource(R.string.remove_goal), { onRemove(goal) })
    }
    Segments(
      listOf(stringResource(R.string.time), stringResource(R.string.per_week)),
      if (perWeek) 1 else 0,
      { perWeek = it == 1 },
      Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      height = 50.dp,
    )
    if (perWeek) WeekForm(week, lastWeek, onSaveWeek)
    else TimeForm(picked, { picked = it }, efforts, goal, onSaveTime)
  }
}

/** Five kilometres first, the distance most people race. */
private fun firstWithout(goals: List<TimeGoal>): RaceDistance {
  val open = RaceDistance.entries - goals.map { it.distance }.toSet()
  return if (open.isEmpty() || RaceDistance.FIVE_KM in open) RaceDistance.FIVE_KM else open.first()
}

@Composable
private fun ColumnScope.TimeForm(
  distance: RaceDistance,
  onDistance: (RaceDistance) -> Unit,
  efforts: List<Effort>,
  goal: TimeGoal?,
  onSave: (TimeGoal) -> Unit,
) {
  val record = remember(efforts) { recordsOf(efforts) }[distance]
  val wheels = distance.wheels
  val start =
    remember(distance) {
      wheels.positionOf(goal?.movingMs ?: distance.suggestedMs(record?.movingMs))
    }
  var big by rememberSaveable(distance) { mutableIntStateOf(start.first) }
  var small by rememberSaveable(distance) { mutableIntStateOf(start.second) }
  val ms = wheels.ms(big, small)
  val hours = distance == RaceDistance.HALF_MARATHON
  val beaten = record != null && record.movingMs / 1000 <= ms / 1000
  Form(
    stringResource(R.string.save_goal),
    { onSave(TimeGoal(distance, ms)) },
    enabled = !beaten && ms > 0,
  ) { room ->
    Quiet(stringResource(R.string.run_this_far))
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
      Modifier.padding(top = 8.dp, bottom = 24.dp),
      Arrangement.spacedBy(8.dp),
      Arrangement.spacedBy(8.dp),
    ) {
      RaceDistance.entries.forEach {
        Pill(nameOf(it), it == distance, Palette.run, Palette.onBright, Palette.raised, Palette.text) {
          onDistance(it)
        }
      }
    }
    Quiet(stringResource(if (hours) R.string.in_hours else R.string.in_time))
    Wheels(
      listOf(
        Wheel(
          stringResource(if (hours) R.string.hours_word else R.string.minutes_word),
          remember(wheels) { wheels.big.map { it.toString() } },
          big,
        ) { big = it },
        Wheel(
          stringResource(if (hours) R.string.minutes_word else R.string.seconds_word),
          remember(wheels) { wheels.small.map { it.toString().padStart(2, '0') } },
          small,
          loops = true,
        ) { small = it },
      ),
      wheelNumbers(136.dp),
      Modifier.padding(top = 12.dp, bottom = 8.dp),
      between = ":",
      height = (room - TIME_FORM_REST).coerceIn(280.dp, 332.dp),
    )
    Summary {
      Line(
        stringResource(R.string.needed_pace),
        formatPace(paceSecPerKm(distance.meters, ms)),
        stringResource(R.string.per_km),
      )
      Line(
        stringResource(if (beaten) R.string.record_is_faster else R.string.current_record),
        record?.let { formatDuration(it.movingMs) } ?: stringResource(R.string.never),
        quiet = record == null,
      )
    }
  }
}

@Composable
private fun ColumnScope.WeekForm(goal: WeekGoal, lastWeek: WeekTotals, onSave: (WeekGoal) -> Unit) {
  var run by rememberSaveable { mutableIntStateOf(weekKilometres.nearest((goal.runM ?: 0) / 1000)) }
  var walk by rememberSaveable { mutableIntStateOf(weekKilometres.nearest((goal.walkM ?: 0) / 1000)) }
  var time by rememberSaveable {
    mutableIntStateOf(weekMinutes.nearest(((goal.movingMs ?: 0) / 60_000).toInt()))
  }
  val none = stringResource(R.string.no_goal)
  val kilometres = remember(none) { weekKilometres.map { if (it == 0) none else "$it" } }
  val hours = remember(none) { weekMinutes.map { if (it == 0) none else formatHours(it * 60_000L) } }
  val names =
    listOf(R.string.week_run, R.string.week_walk, R.string.week_time).map { stringResource(it) }
  Form(
    stringResource(R.string.save_goal),
    {
      onSave(
        WeekGoal(
          runM = (weekKilometres[run] * 1000).takeIf { it > 0 },
          walkM = (weekKilometres[walk] * 1000).takeIf { it > 0 },
          movingMs = (weekMinutes[time] * 60_000L).takeIf { it > 0 },
        )
      )
    },
  ) {
    Quiet(stringResource(R.string.reach_every_week))
    Row(Modifier.padding(start = WHEELS_INSET, end = WHEELS_INSET, top = 20.dp)) {
      names.forEachIndexed { index, name -> Head(name, laneColors[index], Modifier.weight(1f)) }
    }
    Wheels(
      listOf(
        Wheel(names[0], kilometres, run) { run = it },
        Wheel(names[1], kilometres, walk) { walk = it },
        Wheel(names[2], hours, time) { time = it },
      ),
      wheelNumbers(62.dp),
      height = 280.dp,
      lens = 88.dp,
    )
    Text(
      stringResource(R.string.last_week),
      Modifier.padding(bottom = 8.dp),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
    Summary {
      Line(stringResource(R.string.run), formatShortKm(lastWeek.runM), stringResource(R.string.km))
      Line(stringResource(R.string.walk), formatShortKm(lastWeek.walkM), stringResource(R.string.km))
      Line(stringResource(R.string.time), formatHours(lastWeek.movingMs), stringResource(R.string.hour))
    }
  }
}

/**
 * What to fill in, with the button to save it always in sight below. [content] gets the height it
 * can use before it has to scroll.
 */
@Composable
private fun ColumnScope.Form(
  save: String,
  onSave: () -> Unit,
  enabled: Boolean = true,
  content: @Composable ColumnScope.(Dp) -> Unit,
) {
  BoxWithConstraints(Modifier.weight(1f)) {
    val room = maxHeight
    Column(
      Modifier.fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
      content(room)
    }
  }
  BigButton(
    save,
    onSave,
    Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
    enabled = enabled,
    height = 72.dp,
  )
}

/** The height of everything on the form for a time but the wheels. */
private val TIME_FORM_REST = 292.dp

/** Large enough without the text size of the phone, which the lens does not follow. */
@Composable
private fun wheelNumbers(size: Dp): TextStyle =
  with(LocalDensity.current) { Numbers.large.copy(fontSize = size.toSp(), lineHeight = size.toSp()) }

private val laneColors = listOf(Palette.run, Palette.walk, DarkColors.amber)

private fun List<Int>.nearest(value: Int): Int =
  indices.minBy { kotlin.math.abs(this[it] - value) }

@Composable
private fun Head(name: String, color: Color, modifier: Modifier) {
  Row(
    modifier,
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
  ) {
    Spacer(Modifier.size(8.dp).background(color, CircleShape))
    Text(name, color = Palette.text, maxLines = 1, style = MaterialTheme.typography.titleMedium)
  }
}

@Composable
private fun Quiet(text: String) {
  Text(text, color = Palette.textSecond, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Summary(content: @Composable () -> Unit) {
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 4.dp)
  ) {
    content()
  }
}

@Composable
private fun Line(label: String, value: String, unit: String? = null, quiet: Boolean = false) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      label,
      Modifier.weight(1f),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
    if (quiet) {
      Text(value, color = Palette.textSecond, style = MaterialTheme.typography.bodyLarge)
    } else {
      Row {
        Text(value, Modifier.alignByBaseline(), color = Palette.text, style = Numbers.small)
        if (unit != null) {
          Text(
            unit,
            Modifier.alignByBaseline().padding(start = 4.dp),
            color = Palette.textSecond,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    }
  }
}

private val noGoals = emptyList<TimeGoal>()
private val lastWeekPreview = WeekTotals(16_200.0, 4_000.0, 8_040_000)

@Preview(name = "target baru", widthDp = 412, heightDp = 915)
@Composable
private fun NewGoalPreview() = LopaTheme {
  GoalScreen(previewEfforts, noGoals, WeekGoal(), lastWeekPreview, null, weekly = false)
}

@Preview(name = "target baru di HP pendek", widthDp = 375, heightDp = 794)
@Composable
private fun ShortGoalPreview() = LopaTheme {
  GoalScreen(previewEfforts, noGoals, WeekGoal(), lastWeekPreview, null, weekly = false)
}

@Preview(name = "target setengah maraton", widthDp = 360, heightDp = 800)
@Composable
private fun HalfMarathonPreview() = LopaTheme {
  val goals = listOf(TimeGoal(RaceDistance.HALF_MARATHON, 6_300_000))
  GoalScreen(previewEfforts, goals, WeekGoal(), lastWeekPreview, RaceDistance.HALF_MARATHON, weekly = false)
}

@Preview(name = "target minggu", widthDp = 412, heightDp = 915)
@Composable
private fun WeekGoalPreview() = LopaTheme {
  val week = WeekGoal(20_000, 6_000, 9_000_000)
  GoalScreen(previewEfforts, noGoals, week, lastWeekPreview, null, weekly = true)
}
