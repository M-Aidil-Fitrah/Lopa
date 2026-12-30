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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.lopa.app.format.nameToSave
import com.lopa.app.ui.theme.LopaTheme
import kotlinx.coroutines.launch

@Composable
fun EditRoute(id: String, onBack: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  WithRecording(id, onGone = onBack) { recording ->
    EditScreen(
      recording,
      onBack = onBack,
      onSave = { activity, name, feel ->
        scope.launch {
          app.store.edit(id, activity, name, feel)
          onBack()
        }
      },
    )
  }
}

@Composable
private fun EditScreen(
  recording: RecordingEntity,
  onBack: () -> Unit = {},
  onSave: (ActivityType, String?, Feel?) -> Unit = { _, _, _ -> },
) {
  var activity by rememberSaveable { mutableStateOf(recording.activity) }
  var name by rememberSaveable { mutableStateOf(recording.name) }
  var feel by rememberSaveable { mutableStateOf(recording.feel) }
  val usual = usualName(activity, recording.startedAtMs)

  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), Arrangement.spacedBy(16.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
      Text(stringResource(R.string.edit_recording), style = MaterialTheme.typography.headlineMedium)
      TextButton(onBack) { Text(stringResource(R.string.cancel)) }
    }
    Column(
      Modifier.weight(1f).verticalScroll(rememberScrollState()),
      Arrangement.spacedBy(24.dp),
    ) {
      Column {
        Text(stringResource(R.string.kind), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ActivityType.entries.forEach { option ->
            FilterChip(
              selected = option == activity,
              onClick = { activity = option },
              label = { Text(stringResource(labelOf(option))) },
            )
          }
        }
      }
      NameField(name ?: usual, usual) { name = it }
      FeelChips(feel) { feel = it }
    }
    Button(
      { onSave(activity, nameToSave(name, usual), feel) },
      Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
      Text(stringResource(R.string.save))
    }
  }
}

@Preview(name = "ubah", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun EditPreview() = LopaTheme(darkTheme = true) { Surface { EditScreen(previewRun) } }
