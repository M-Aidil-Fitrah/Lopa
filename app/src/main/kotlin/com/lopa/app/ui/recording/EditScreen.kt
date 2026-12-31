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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.Edits
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.nameToSave
import com.lopa.app.photo.Photo
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.parts.ActivitySwitch
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.Labelled
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.photo.PhotosOf
import com.lopa.app.ui.photo.rememberPhotoPicker
import com.lopa.app.ui.shoes.ExtrasCard
import com.lopa.app.ui.shoes.PickShoe
import com.lopa.app.ui.shoes.WornShoe
import com.lopa.app.ui.shoes.rememberShoes
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlinx.coroutines.launch

@Composable
fun EditRoute(id: String, onBack: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  val photos by remember(id) { app.photos.of(id) }.collectAsStateWithLifecycle(emptyList())
  val shoes = rememberShoes().orEmpty()
  WithRecording(id, onGone = onBack) { recording ->
    EditScreen(
      recording,
      photos,
      shoes,
      onAddPhoto = rememberPhotoPicker(id),
      onDeletePhoto = { app.scope.launch { app.photos.delete(it.id) } },
      onBack = onBack,
      onDelete = { app.scope.launch { app.store.delete(id) } },
      onSave = {
        scope.launch {
          app.store.edit(id, it)
          onBack()
        }
      },
    )
  }
}

@Composable
private fun EditScreen(
  recording: RecordingEntity,
  photos: List<Photo> = emptyList(),
  shoes: List<WornShoe> = emptyList(),
  onAddPhoto: () -> Unit = {},
  onDeletePhoto: (Photo) -> Unit = {},
  onBack: () -> Unit = {},
  onDelete: () -> Unit = {},
  onSave: (Edits) -> Unit = {},
) {
  var activity by rememberSaveable { mutableStateOf(recording.activity) }
  var name by rememberSaveable { mutableStateOf(recording.name) }
  var feel by rememberSaveable { mutableStateOf(recording.feel) }
  var shoeId by rememberSaveable { mutableStateOf(recording.shoeId) }
  var hidesStart by rememberSaveable { mutableStateOf(recording.hidesStart) }
  var deleting by rememberSaveable { mutableStateOf(false) }
  var picking by rememberSaveable { mutableStateOf(false) }
  val usual = usualName(activity, recording.startedAtMs)
  if (picking) {
    PickShoe(
      shoes,
      shoeId,
      {
        shoeId = it
        picking = false
      },
      { picking = false },
    )
    return
  }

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
      Labelled(stringResource(R.string.photos)) { PhotosOf(photos, onAddPhoto, onDeletePhoto) }
      ExtrasCard(shoes, shoeId, { picking = true }, hidesStart) { hidesStart = it }
      TextLink(
        stringResource(R.string.delete_recording),
        { deleting = true },
        Modifier.align(Alignment.CenterHorizontally),
        Palette.red,
      )
    }
    BigButton(
      stringResource(R.string.save),
      { onSave(Edits(activity, nameToSave(name, usual), feel, shoeId, hidesStart)) },
      Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
      activity.color,
    )
  }
  if (deleting) {
    Confirm(
      stringResource(R.string.delete_question, name ?: usual),
      R.string.delete_warning,
      R.string.delete,
      { deleting = false },
      onDelete,
    )
  }
}

@Preview(name = "ubah", widthDp = 412, heightDp = 915)
@Composable
private fun EditPreview() = LopaTheme { EditScreen(previewRun) }
