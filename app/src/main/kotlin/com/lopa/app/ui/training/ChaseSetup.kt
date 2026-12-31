package com.lopa.app.ui.training

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatRecordDate
import com.lopa.app.progress.TimeGoal
import com.lopa.app.training.Chase
import com.lopa.app.training.PaceChoice
import com.lopa.app.training.paceChoices
import com.lopa.app.ui.kilo.MovingKilo
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.Pill
import com.lopa.app.ui.progress.previewEfforts
import com.lopa.app.ui.progress.previewRuns
import com.lopa.app.ui.progress.previewToday
import com.lopa.app.ui.recording.nameOf
import com.lopa.app.ui.progress.nameOf
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneId

/** Picks how fast and how far Kilo runs. */
@Composable
fun ChaseSetup(
  start: Chase?,
  goals: List<TimeGoal>,
  efforts: List<Effort>,
  recordings: List<RecordingEntity>,
  today: LocalDate,
  onStart: (Chase) -> Unit,
  onBack: () -> Unit,
) {
  var distanceM by rememberSaveable(start) { mutableIntStateOf(start?.distanceM ?: 5_000) }
  val choices =
    remember(distanceM, goals, efforts, recordings) {
      paceChoices(distanceM, goals, efforts, recordings)
    }
  // The place in the list, or one past its end for a pace of one's own.
  var picked by rememberSaveable(start) {
    val known = choices.indexOfFirst { it.paceSecPerKm == start?.paceSecPerKm }
    mutableIntStateOf(if (start == null) 0 else if (known >= 0) known else choices.size)
  }
  var own by rememberSaveable(start) { mutableIntStateOf(start?.paceSecPerKm ?: USUAL_PACE) }
  val pace = choices.getOrNull(picked)?.paceSecPerKm ?: own
  SetUp(
    stringResource(R.string.chase_kilo),
    stringResource(R.string.start_chase),
    { onStart(Chase(pace, distanceM)) },
    onBack,
  ) {
    KiloCard(pace)
    Text(
      stringResource(R.string.kilo_speed),
      Modifier.padding(top = 4.dp).semantics { heading() },
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    SettingsCard {
      choices.forEachIndexed { index, choice ->
        ChoiceRow(
          index == picked,
          title(choice),
          detail(choice, today),
          { picked = index },
        ) {
          Text(formatPace(choice.paceSecPerKm), color = Palette.text, style = Numbers.small)
        }
      }
      ChoiceRow(
        picked !in choices.indices,
        stringResource(R.string.own_pace),
        stringResource(R.string.own_pace_detail),
        {
          own = pace
          picked = choices.size
        },
      ) {
        if (picked in choices.indices) {
          LopaIcon(R.drawable.ic_chevron, 20.dp, Palette.textSecond)
        } else {
          Stepper(
            stringResource(R.string.pace),
            formatPace(own),
            step(own, -5, PACES) { own = it },
            step(own, 5, PACES) { own = it },
          )
        }
      }
    }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      (DISTANCES + (start?.distanceM ?: 5_000)).distinct().sorted().forEach {
        Pill(stringResource(R.string.kilometres, "${it / 1_000}"), it == distanceM) { distanceM = it }
      }
    }
  }
}

private const val USUAL_PACE = 360
private val DISTANCES = listOf(1_000, 3_000, 5_000, 10_000)

@Composable
private fun title(choice: PaceChoice): String =
  when {
    choice.goal != null -> stringResource(R.string.goal_over, nameOf(choice.goal.distance))
    choice.record != null -> stringResource(R.string.record_over, nameOf(choice.record.distance))
    else -> stringResource(R.string.last_run)
  }

@Composable
private fun detail(choice: PaceChoice, today: LocalDate): String =
  when {
    choice.goal != null -> stringResource(R.string.under_time, formatDuration(choice.goal.movingMs))
    choice.record != null -> {
      val zone = ZoneId.systemDefault()
      val date =
        formatRecordDate(choice.record.startedAtMs, today, zone, stringResource(R.string.today_word))
      "${formatDuration(choice.record.movingMs)}, $date"
    }
    else ->
      choice.run!!.let {
        "${nameOf(it)}, ${stringResource(R.string.kilometres, formatDistanceKm(it.distanceM))}"
      }
  }

@Composable
private fun ChoiceRow(
  picked: Boolean,
  title: String,
  detail: String,
  onPick: () -> Unit,
  end: @Composable () -> Unit,
) {
  Row(
    Modifier.fillMaxWidth()
      .selectable(picked, role = Role.RadioButton, onClick = onPick)
      .heightIn(min = 64.dp)
      .padding(start = 20.dp, end = 16.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically,
  ) {
    val ring by animateColorAsState(if (picked) Palette.amber else Palette.lane)
    val dot by animateDpAsState(if (picked) 7.dp else 1.dp)
    Spacer(Modifier.size(22.dp).border(if (picked) dot else 2.dp, ring, CircleShape))
    Column(Modifier.weight(1f)) {
      Text(title, color = Palette.text, style = MaterialTheme.typography.titleMedium)
      Text(detail, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
    }
    end()
  }
}

/** Kilo is already on the way, with the runner behind. */
@Composable
private fun KiloCard(paceSecPerKm: Int) {
  Box(
    Modifier.fillMaxWidth()
      .height(236.dp)
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.amber)
      .drawBehind {
        for (line in 0..2) {
          val y = size.height - (20 + 16 * line).dp.toPx()
          drawLine(Palette.onBright.copy(alpha = .38f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
        }
      }
  ) {
    Column(Modifier.padding(start = 20.dp, top = 20.dp)) {
      Text(
        stringResource(R.string.kilo_runs_evenly),
        color = Palette.onBright,
        style = MaterialTheme.typography.bodyLarge,
      )
      Row {
        Text(
          formatPace(paceSecPerKm),
          Modifier.alignByBaseline(),
          color = Palette.onBright,
          style = Numbers.large,
        )
        Text(
          stringResource(R.string.per_km),
          Modifier.alignByBaseline().padding(start = 8.dp),
          color = Palette.onBright,
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
    YouPill(
      Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 38.dp),
      Palette.onBright,
      Palette.amber,
    )
    MovingKilo(
      ActivityType.RUN,
      Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 44.dp).size(136.dp),
    )
  }
}

@Composable
internal fun YouPill(modifier: Modifier = Modifier, back: Color = Palette.cream, color: Color = Palette.deep) {
  Box(
    modifier.height(32.dp).background(back, CircleShape).padding(horizontal = 12.dp),
    Alignment.Center,
  ) {
    Text(stringResource(R.string.you), color = color, style = MaterialTheme.typography.labelMedium)
  }
}

@Preview(name = "atur kejar kilo", widthDp = 412, heightDp = 915)
@Composable
private fun ChaseSetupPreview() = LopaTheme {
  ChaseSetup(
    null,
    listOf(TimeGoal(RaceDistance.FIVE_KM, 1_500_000)),
    previewEfforts,
    previewRuns.asReversed(),
    previewToday,
    {},
    {},
  )
}

@Preview(name = "atur kejar kilo sendiri", widthDp = 412, heightDp = 915)
@Composable
private fun OwnPacePreview() = LopaTheme {
  ChaseSetup(Chase(345, 21_000), emptyList(), emptyList(), emptyList(), previewToday, {}, {})
}
