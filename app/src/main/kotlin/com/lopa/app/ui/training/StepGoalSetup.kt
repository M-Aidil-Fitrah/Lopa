package com.lopa.app.ui.training

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatShortKm
import com.lopa.app.steps.USUAL_STRIDE_M
import com.lopa.app.training.StepGoal
import com.lopa.app.ui.parts.Wheel
import com.lopa.app.ui.parts.Wheels
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** How many steps a walk should have. The first value of the wheel is no goal at all. */
@Composable
fun StepGoalSetup(start: StepGoal?, onSave: (StepGoal?) -> Unit, onBack: () -> Unit) {
  var at by rememberSaveable { mutableIntStateOf(STEPS.nearest(start?.steps ?: 0)) }
  val none = stringResource(R.string.no_goal)
  val values = remember(none) { STEPS.map { if (it == 0) none else formatCount(it) } }
  val steps = STEPS[at]
  SetUp(
    stringResource(R.string.step_goal),
    stringResource(R.string.save_goal),
    { onSave(if (steps == 0) null else StepGoal(steps)) },
    onBack,
    color = Palette.walk,
  ) {
    StepWheel(R.string.walk_at_least, values, at) { at = it }
    StepsMean(steps)
  }
}

@Composable
private fun StepWheel(@StringRes about: Int, values: List<String>, at: Int, onTurn: (Int) -> Unit) {
  Text(
    stringResource(about),
    color = Palette.textSecond,
    style = MaterialTheme.typography.bodyLarge,
  )
  Wheels(
    listOf(Wheel(stringResource(R.string.steps), values, at, onTurn = onTurn)),
    Numbers.large.copy(
      fontSize = with(LocalDensity.current) { 112.dp.toSp() },
      lineHeight = with(LocalDensity.current) { 112.dp.toSp() },
    ),
  )
}

/** What this many steps come down to. */
@Composable
private fun StepsMean(steps: Int) {
  Text(
    if (steps == 0) stringResource(R.string.no_step_goal)
    else
      stringResource(
        R.string.steps_mean,
        formatShortKm(steps * USUAL_STRIDE_M),
        (steps / STEPS_PER_MINUTE).roundToInt(),
      ),
    Modifier.fillMaxWidth(),
    color = Palette.textSecond,
    textAlign = TextAlign.Center,
    style = MaterialTheme.typography.bodyLarge,
  )
}

private val STEPS = listOf(0) + (1_000..30_000 step 500)
private const val STEPS_PER_MINUTE = 110.0

private fun List<Int>.nearest(value: Int): Int = indices.minBy { abs(this[it] - value) }

/** How many steps every day should have. */
@Composable
fun DayGoalRoute(onClose: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val goal by app.dailySteps.days.goal.collectAsStateWithLifecycle(null)
  DayGoalSetup(
    goal ?: return,
    onSave = {
      // Saving goes on after this screen has closed.
      app.scope.launch { app.dailySteps.days.setGoal(it) }
      onClose()
    },
    onBack = onClose,
  )
}

@Composable
private fun DayGoalSetup(start: Int, onSave: (Int) -> Unit, onBack: () -> Unit) {
  val steps = remember { STEPS.drop(2) }
  var at by rememberSaveable { mutableIntStateOf(steps.nearest(start)) }
  SetUp(
    stringResource(R.string.day_goal),
    stringResource(R.string.save_goal),
    { onSave(steps[at]) },
    onBack,
    color = Palette.walk,
  ) {
    StepWheel(R.string.walk_every_day, remember { steps.map(::formatCount) }, at) { at = it }
    StepsMean(steps[at])
  }
}

@Preview(name = "target langkah", widthDp = 412, heightDp = 915)
@Composable
private fun StepGoalPreview() = LopaTheme { StepGoalSetup(StepGoal(4_000), {}, {}) }

@Preview(name = "target harian", widthDp = 412, heightDp = 915)
@Composable
private fun DayGoalPreview() = LopaTheme { DayGoalSetup(8_000, {}, {}) }
