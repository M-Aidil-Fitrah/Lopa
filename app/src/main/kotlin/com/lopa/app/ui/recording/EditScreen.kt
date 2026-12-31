package com.lopa.app.ui.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.lopa.app.data.edits
import com.lopa.app.format.nameToSave
import com.lopa.app.ui.parts.ActivitySwitch
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.Labelled
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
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
          app.store.edit(id, recording.edits().copy(activity = activity, name = name, feel = feel))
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

  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding().imePadding()) {
    ScreenTitle(
      R.drawable.ic_close,
      stringResource(R.string.cancel),
      stringResource(R.string.edit_recording),
      onBack,
    )
    Column(
      Modifier.weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      Arrangement.spacedBy(24.dp),
    ) {
      Labelled(stringResource(R.string.kind)) {
        ActivitySwitch(activity, { activity = it }, Modifier.fillMaxWidth(), height = 56.dp)
      }
      NameField(name ?: usual, usual) { name = it }
      FeelPills(feel) { feel = it }
    }
    BigButton(
      stringResource(R.string.save),
      { onSave(activity, nameToSave(name, usual), feel) },
      Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
      activity.color,
    )
  }
}

@Preview(name = "ubah", widthDp = 412, heightDp = 915)
@Composable
private fun EditPreview() = LopaTheme { EditScreen(previewRun) }
