package com.lopa.app.ui.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Feel
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.nameToSave
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.theme.LopaTheme
import kotlinx.coroutines.launch

/** Opens after finishing. The recording is already saved, so leaving this screen loses nothing. */
@Composable
fun SaveRoute(id: String, onSaved: () -> Unit, onGone: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  WithRecording(id, onGone) { recording ->
    SaveScreen(
      recording,
      onSave = { name, feel ->
        scope.launch {
          app.store.edit(id, recording.activity, name, feel)
          onSaved()
        }
      },
      onDiscard = { scope.launch { app.store.delete(id) } },
    )
  }
}

@Composable
private fun SaveScreen(
  recording: RecordingEntity,
  onSave: (String?, Feel?) -> Unit = { _, _ -> },
  onDiscard: () -> Unit = {},
) {
  val usual = usualName(recording.activity, recording.startedAtMs)
  var name by rememberSaveable { mutableStateOf(recording.name) }
  var feel by rememberSaveable { mutableStateOf(recording.feel) }
  var confirming by rememberSaveable { mutableStateOf(false) }
  val run = recording.activity == ActivityType.RUN
  val km = formatDistanceKm(recording.distanceM)

  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), Arrangement.spacedBy(16.dp)) {
    Column(
      Modifier.weight(1f).verticalScroll(rememberScrollState()),
      Arrangement.spacedBy(24.dp),
    ) {
      Text(
        stringResource(if (run) R.string.run_done else R.string.walk_done),
        style = MaterialTheme.typography.headlineMedium,
      )
      Surface(
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
      ) {
        Column(Modifier.padding(20.dp)) {
          Text(stringResource(R.string.kilometres, km), style = MaterialTheme.typography.displayMedium)
          Text(summaryOf(recording), style = MaterialTheme.typography.titleMedium)
        }
      }
      NameField(name ?: usual, usual) { name = it }
      FeelChips(feel) { feel = it }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OutlinedButton({ confirming = true }, Modifier.heightIn(min = 56.dp)) {
        Text(stringResource(R.string.discard))
      }
      Button({ onSave(nameToSave(name, usual), feel) }, Modifier.weight(1f).heightIn(min = 56.dp)) {
        Text(stringResource(if (run) R.string.save_run else R.string.save_walk))
      }
    }
  }
  if (confirming) {
    Confirm(
      title = stringResource(R.string.discard_question, km),
      text = R.string.discard_warning,
      action = R.string.discard,
      onDismiss = { confirming = false },
      onConfirm = onDiscard,
    )
  }
}

/** "42:43, pace 5:20" for a run, "37:00, 4.290 langkah" for a walk. */
@Composable
private fun summaryOf(recording: RecordingEntity): String {
  val time = formatDuration(recording.movingMs)
  return if (recording.activity == ActivityType.RUN) {
    val pace = formatPace(paceSecPerKm(recording.distanceM, recording.movingMs))
    stringResource(R.string.time_and_pace, time, pace)
  } else {
    stringResource(R.string.time_and_steps, time, formatCount(recording.steps))
  }
}

@Preview(name = "simpan", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun SavePreview() = LopaTheme(darkTheme = true) { Surface { SaveScreen(previewRun) } }

internal val previewRun =
  RecordingEntity(
    id = "1",
    activity = ActivityType.RUN,
    startedAtMs = 1_798_583_040_000,
    endedAtMs = 1,
    distanceM = 8_020.0,
    movingMs = 2_563_000,
    pointCount = 2_560,
    longestGapMs = 3_000,
    steps = 7_100,
    updatedAtMs = 0,
    feel = Feel.RIGHT,
  )
