package com.lopa.app.ui.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Feel
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.edits
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.nameToSave
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.progress.HeldRecord
import com.lopa.app.progress.recordsOf
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.progress.nameOf
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlinx.coroutines.launch

/** Opens after finishing. The recording is already saved, so leaving this screen loses nothing. */
@Composable
fun SaveRoute(id: String, onSaved: () -> Unit, onGone: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(emptyList())
  WithRecording(id, onGone) { recording ->
    SaveScreen(
      recording,
      recordsOf(efforts, id).firstOrNull(),
      onClose = onSaved,
      onSave = { name, feel ->
        scope.launch {
          app.store.edit(id, recording.edits().copy(name = name, feel = feel))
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
  record: HeldRecord? = null,
  onClose: () -> Unit = {},
  onSave: (String?, Feel?) -> Unit = { _, _ -> },
  onDiscard: () -> Unit = {},
) {
  val usual = usualName(recording.activity, recording.startedAtMs)
  var name by rememberSaveable { mutableStateOf(recording.name) }
  var feel by rememberSaveable { mutableStateOf(recording.feel) }
  var confirming by rememberSaveable { mutableStateOf(false) }
  val run = recording.activity == ActivityType.RUN
  val km = formatDistanceKm(recording.distanceM)

  val save = { onSave(nameToSave(name, usual), feel) }
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding().imePadding()) {
    ScreenTitle(
      R.drawable.ic_close,
      stringResource(R.string.close),
      stringResource(if (run) R.string.run_done else R.string.walk_done),
      onClose,
    )
    Column(
      Modifier.weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      Arrangement.spacedBy(24.dp),
    ) {
      Result(recording, record)
      NameField(name ?: usual, usual) { name = it }
      FeelPills(feel) { feel = it }
    }
    Row(
      Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
      Arrangement.spacedBy(12.dp),
    ) {
      BigButton(
        stringResource(R.string.discard),
        { confirming = true },
        Modifier.width(120.dp),
        Palette.raised,
      )
      BigButton(
        stringResource(if (run) R.string.save_run else R.string.save_walk),
        save,
        Modifier.weight(1f),
        recording.activity.color,
      )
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

/** The card with the result, and Kilo who cheers for it. */
@Composable
private fun Result(recording: RecordingEntity, record: HeldRecord?) {
  val color = recording.activity.color
  Box(
    Modifier.fillMaxWidth()
      .height(176.dp)
      .clip(RoundedCornerShape(28.dp))
      .background(color)
      .drawBehind { bend(lerp(color, Palette.onBright, .16f)) }
  ) {
    Column(
      Modifier.align(Alignment.CenterStart).padding(start = 20.dp),
      Arrangement.spacedBy(4.dp),
    ) {
      Row {
        Text(
          formatDistanceKm(recording.distanceM),
          Modifier.alignByBaseline(),
          color = Palette.onBright,
          style = Numbers.large,
        )
        Text(
          stringResource(R.string.km),
          Modifier.alignByBaseline().padding(start = 4.dp),
          color = Palette.onBright,
          style = MaterialTheme.typography.titleLarge,
        )
      }
      Text(
        summaryOf(recording),
        color = Palette.onBright,
        style = MaterialTheme.typography.titleMedium,
      )
      if (record != null) {
        Text(
          stringResource(
            if (record.beforeMs == null) R.string.first_time_over else R.string.new_record_time,
            nameOf(record.distance),
            formatDuration(record.movingMs),
          ),
          color = Palette.onBright,
          style = MaterialTheme.typography.bodyLarge,
        )
      }
    }
    Kilo(
      KiloPose.CHEERING,
      Modifier.align(Alignment.BottomEnd).offset(x = 16.dp, y = 12.dp).size(188.dp),
    )
  }
}

/** The end of a track around the lower right corner. */
private fun DrawScope.bend(color: Color) {
  val middle = Offset(size.width - 40.dp.toPx(), size.height + 24.dp.toPx())
  listOf(168, 124, 80).forEach {
    drawCircle(color, it.dp.toPx(), middle, style = Stroke(20.dp.toPx()))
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

@Preview(name = "simpan", widthDp = 412, heightDp = 915)
@Composable
private fun SavePreview() = LopaTheme {
  SaveScreen(previewRun, HeldRecord(RaceDistance.FIVE_KM, 1_560_000, 1_581_000))
}

@Preview(name = "simpan jalan", widthDp = 360, heightDp = 640)
@Composable
private fun SaveWalkPreview() = LopaTheme {
  SaveScreen(previewRun.copy(activity = ActivityType.WALK, distanceM = 12_100.0, feel = null))
}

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
