package com.lopa.app.ui.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Feel
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.DayPart
import com.lopa.app.format.dayPart
import java.time.ZoneId
import kotlinx.coroutines.flow.map

private const val LONGEST_NAME = 60

private class Loaded(val recording: RecordingEntity?)

/** Shows [content] once the recording is read, and calls [onGone] when it is deleted. */
@Composable
fun WithRecording(id: String, onGone: () -> Unit, content: @Composable (RecordingEntity) -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val loaded by
    remember(id) { app.store.recording(id).map(::Loaded) }.collectAsStateWithLifecycle(null)
  val recording = (loaded ?: return).recording
  if (recording == null) LaunchedEffect(id) { onGone() } else content(recording)
}

/** The name the runner chose, or one like "Lari pagi". */
@Composable
fun nameOf(recording: RecordingEntity): String =
  recording.name ?: usualName(recording.activity, recording.startedAtMs)

@Composable
fun usualName(activity: ActivityType, startedAtMs: Long): String {
  val part =
    when (dayPart(startedAtMs, ZoneId.systemDefault())) {
      DayPart.MORNING -> R.string.morning
      DayPart.NOON -> R.string.noon
      DayPart.AFTERNOON -> R.string.afternoon
      DayPart.NIGHT -> R.string.night
    }
  return stringResource(R.string.usual_name, stringResource(labelOf(activity)), stringResource(part))
}

fun labelOf(activity: ActivityType): Int =
  if (activity == ActivityType.RUN) R.string.run else R.string.walk

fun labelOf(feel: Feel): Int =
  when (feel) {
    Feel.EASY -> R.string.feel_easy
    Feel.RIGHT -> R.string.feel_right
    Feel.HARD -> R.string.feel_hard
    Feel.VERY_HARD -> R.string.feel_very_hard
  }

@Composable
fun NameField(name: String, usual: String, onChange: (String) -> Unit) {
  OutlinedTextField(
    value = name,
    onValueChange = { onChange(it.take(LONGEST_NAME)) },
    modifier = Modifier.fillMaxWidth(),
    label = { Text(stringResource(R.string.name)) },
    placeholder = { Text(usual) },
    singleLine = true,
    keyboardOptions =
      KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
  )
}

/** Tapping the chosen feeling again clears it. */
@Composable
fun FeelChips(feel: Feel?, onChange: (Feel?) -> Unit) {
  Column {
    Text(stringResource(R.string.feel), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Feel.entries.forEach { option ->
        FilterChip(
          selected = option == feel,
          onClick = { onChange(option.takeIf { it != feel }) },
          label = { Text(stringResource(labelOf(option))) },
        )
      }
    }
  }
}
