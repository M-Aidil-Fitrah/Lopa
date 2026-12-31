package com.lopa.app.ui.training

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatShortKm
import com.lopa.app.training.StepGoal
import com.lopa.app.ui.parts.Wheel
import com.lopa.app.ui.parts.Wheels
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map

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
    Text(
      stringResource(R.string.walk_at_least),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
    Wheels(
      listOf(Wheel(stringResource(R.string.steps), values, at) { at = it }),
      Numbers.large.copy(
        fontSize = with(LocalDensity.current) { 112.dp.toSp() },
        lineHeight = with(LocalDensity.current) { 112.dp.toSp() },
      ),
    )
    Text(
      if (steps == 0) stringResource(R.string.no_step_goal)
      else
        stringResource(
          R.string.steps_mean,
          formatShortKm(steps * WALKING_STRIDE_M),
          (steps / STEPS_PER_MINUTE).roundToInt(),
        ),
      Modifier.fillMaxWidth(),
      color = Palette.textSecond,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

private val STEPS = listOf(0) + (1_000..30_000 step 500)
private const val WALKING_STRIDE_M = .72
private const val STEPS_PER_MINUTE = 110.0

private fun List<Int>.nearest(value: Int): Int = indices.minBy { abs(this[it] - value) }

@Preview(name = "target langkah", widthDp = 412, heightDp = 915)
@Composable
private fun StepGoalPreview() = LopaTheme { StepGoalSetup(StepGoal(4_000), {}, {}) }
