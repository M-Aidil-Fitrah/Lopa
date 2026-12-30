package com.lopa.app.ui.record

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.Split
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.kilometreInProgress
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.permission.Missing
import com.lopa.app.permission.canStart
import com.lopa.app.record.CurrentKilometre
import com.lopa.app.record.GpsSignal
import com.lopa.app.record.MAX_ACCURACY_M
import com.lopa.app.record.RecordingService
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.theme.LopaTheme

@Composable
fun RecordRoute(
  onFinished: (String) -> Unit,
  onOpenRecordings: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val context = LocalContext.current
  val app = context.applicationContext as LopaApp
  val viewModel = viewModel {
    RecordViewModel(app.store, app.session) { activity, resumeId ->
      RecordingService.start(app, activity, resumeId)
    }
  }
  val ui by viewModel.ui.collectAsStateWithLifecycle()
  val readiness = rememberReadiness(app.location, app.steps)
  val fix = rememberFixer()
  val justFinished by app.session.justFinished.collectAsStateWithLifecycle()
  LaunchedEffect(justFinished) {
    justFinished?.let {
      app.session.saveScreenOpened()
      onFinished(it)
    }
  }

  if (ui.run.status != RunStatus.IDLE) {
    RunningScreen(
      run = ui.run,
      onPause = { RecordingService.pause(app) },
      onResume = { RecordingService.resume(app) },
      onFinish = { RecordingService.finish(app) },
    )
  } else if (ui.loaded && justFinished == null) {
    val ready = canStart(readiness.missing)
    IdleScreen(
      unfinished = ui.unfinished,
      readiness = readiness,
      gpsAccuracyM = rememberGpsAccuracy(app.location, enabled = ready),
      xiaomi = isXiaomi(),
      onStart = viewModel::start,
      onContinue = viewModel::continueUnfinished,
      onKeep = viewModel::keepUnfinished,
      onDiscard = viewModel::discardUnfinished,
      onFix = fix,
      onXiaomiAutostart = context::openXiaomiAutostart,
      onXiaomiBattery = context::openXiaomiBattery,
      onOpenRecordings = onOpenRecordings,
      onOpenSettings = onOpenSettings,
    )
  }
}

@Composable
private fun IdleScreen(
  unfinished: RecordingEntity?,
  readiness: Readiness,
  gpsAccuracyM: Float?,
  xiaomi: Boolean,
  onStart: (ActivityType) -> Unit = {},
  onContinue: () -> Unit = {},
  onKeep: () -> Unit = {},
  onDiscard: () -> Unit = {},
  onFix: (Missing) -> Unit = {},
  onXiaomiAutostart: () -> Unit = {},
  onXiaomiBattery: () -> Unit = {},
  onOpenRecordings: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
) {
  val ready = canStart(readiness.missing)
  Page(Modifier.verticalScroll(rememberScrollState())) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
      Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
      Row {
        TextButton(onOpenRecordings) { Text(stringResource(R.string.history)) }
        TextButton(onOpenSettings) { Text(stringResource(R.string.settings)) }
      }
    }
    if (ready) Text(gpsText(gpsAccuracyM))
    if (unfinished == null) Start(ready, onStart)
    else Unfinished(unfinished, ready, onContinue, onKeep, onDiscard)
    readiness.missing.forEach { missing ->
      Need(textFor(missing, readiness.onlyApproximate)) {
        Button({ onFix(missing) }) { Text(stringResource(actionFor(missing))) }
      }
    }
    if (xiaomi) {
      Need(R.string.need_xiaomi) {
        OutlinedButton(onXiaomiAutostart) { Text(stringResource(R.string.xiaomi_autostart)) }
        OutlinedButton(onXiaomiBattery) { Text(stringResource(R.string.xiaomi_battery)) }
      }
    }
  }
}

@Composable
private fun Start(ready: Boolean, onStart: (ActivityType) -> Unit) {
  var activity by rememberSaveable { mutableStateOf(ActivityType.RUN) }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    FilterChip(
      selected = activity == ActivityType.RUN,
      onClick = { activity = ActivityType.RUN },
      label = { Text(stringResource(R.string.run)) },
    )
    FilterChip(
      selected = activity == ActivityType.WALK,
      onClick = { activity = ActivityType.WALK },
      label = { Text(stringResource(R.string.walk)) },
    )
  }
  val label = if (activity == ActivityType.RUN) R.string.start_run else R.string.start_walk
  MainButton(label, enabled = ready) { onStart(activity) }
}

@Composable
private fun Unfinished(
  recording: RecordingEntity,
  ready: Boolean,
  onContinue: () -> Unit,
  onKeep: () -> Unit,
  onDiscard: () -> Unit,
) {
  var confirming by rememberSaveable { mutableStateOf(false) }
  val title =
    if (recording.activity == ActivityType.WALK) R.string.unfinished_walk
    else R.string.unfinished_run
  val km = formatDistanceKm(recording.distanceM)
  Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
  Text(stringResource(R.string.unfinished_detail, kilometreInProgress(recording.distanceM), km))
  MainButton(R.string.continue_recording, enabled = ready, onClick = onContinue)
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedButton(onKeep) { Text(stringResource(R.string.keep_recording)) }
    TextButton({ confirming = true }) { Text(stringResource(R.string.discard)) }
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

@Composable
private fun RunningScreen(
  run: RunState,
  onPause: () -> Unit = {},
  onResume: () -> Unit = {},
  onFinish: () -> Unit = {},
) {
  val title =
    when {
      run.status == RunStatus.AUTO_PAUSED -> R.string.auto_paused
      run.status == RunStatus.PAUSED -> R.string.paused
      run.activity == ActivityType.RUN -> R.string.run
      else -> R.string.walk
    }
  Page {
    Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
    Text(gpsText(run))
    if (run.distanceFromSteps) Text(stringResource(R.string.distance_from_steps))
    Number(
      R.string.distance,
      stringResource(R.string.kilometres, formatDistanceKm(run.distanceM)),
      MaterialTheme.typography.displayLarge,
    )
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(32.dp)) {
      Number(R.string.time, formatDuration(run.movingMs))
      Number(R.string.average, stringResource(R.string.pace_per_km, formatPace(run.avgPaceSecPerKm)))
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(32.dp)) {
      Number(R.string.steps, formatCount(run.steps))
      Number(
        stringResource(R.string.pace_of_km, run.kilometre.km),
        stringResource(R.string.pace_per_km, formatPace(run.kilometre.paceSecPerKm)),
      )
    }
    Splits(run.splits, Modifier.weight(1f))
    if (run.status != RunStatus.RECORDING) {
      MainButton(R.string.resume, onClick = onResume)
      OutlinedButton(onFinish, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(stringResource(R.string.finish))
      }
    } else {
      MainButton(R.string.pause, onClick = onPause)
    }
  }
}

/** Finished kilometres, the latest on top. */
@Composable
private fun Splits(splits: List<Split>, modifier: Modifier) {
  LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    items(splits.asReversed(), key = { it.km }) { split ->
      Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(stringResource(R.string.km_number, split.km))
        Text(formatPace(paceSecPerKm(1000.0, split.movingMs)))
      }
    }
  }
}

@Composable
private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  Column(
    modifier.fillMaxSize().safeDrawingPadding().padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    content = content,
  )
}

@Composable
private fun Need(@StringRes text: Int, actions: @Composable () -> Unit) {
  Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
      Text(stringResource(text))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
  }
}

@Composable
private fun Number(
  @StringRes label: Int,
  value: String,
  style: TextStyle = MaterialTheme.typography.headlineLarge,
) = Number(stringResource(label), value, style)

@Composable
private fun Number(
  label: String,
  value: String,
  style: TextStyle = MaterialTheme.typography.headlineLarge,
) {
  Column {
    Text(label, style = MaterialTheme.typography.labelLarge)
    Text(value, style = style)
  }
}

@Composable
private fun MainButton(@StringRes label: Int, enabled: Boolean = true, onClick: () -> Unit) {
  Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled) {
    Text(stringResource(label))
  }
}

@Composable
private fun gpsText(run: RunState): String =
  when (run.signal) {
    GpsSignal.LOST -> stringResource(R.string.gps_weak)
    GpsSignal.SEARCHING -> stringResource(R.string.gps_searching)
    GpsSignal.GOOD,
    GpsSignal.WEAK -> gpsText(run.accuracyM)
  }

@Composable
private fun gpsText(accuracyM: Float?): String =
  when {
    accuracyM == null -> stringResource(R.string.gps_searching)
    accuracyM > MAX_ACCURACY_M -> stringResource(R.string.gps_weak)
    else -> stringResource(R.string.gps_good, accuracyM.toInt())
  }

private fun textFor(missing: Missing, onlyApproximate: Boolean): Int =
  when (missing) {
    Missing.FINE_LOCATION ->
      if (onlyApproximate) R.string.need_precise_location else R.string.need_location
    Missing.GPS_OFF -> R.string.need_gps
    Missing.STEPS -> R.string.need_steps
    Missing.NOTIFICATIONS -> R.string.need_notifications
    Missing.BATTERY -> R.string.need_battery
  }

private fun actionFor(missing: Missing): Int =
  when (missing) {
    Missing.FINE_LOCATION -> R.string.allow_location
    Missing.GPS_OFF -> R.string.turn_on_gps
    Missing.STEPS -> R.string.allow_steps
    Missing.NOTIFICATIONS -> R.string.allow_notifications
    Missing.BATTERY -> R.string.allow_battery
  }

@Preview(name = "siap", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ReadyPreview() = LopaTheme {
  Surface { IdleScreen(unfinished = null, readiness = Readiness(), gpsAccuracyM = 4f, xiaomi = false) }
}

@Preview(name = "izin", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun NeedsPreview() = LopaTheme {
  Surface {
    IdleScreen(null, Readiness(Missing.entries), gpsAccuracyM = null, xiaomi = true)
  }
}

@Preview(name = "terputus", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun UnfinishedPreview() = LopaTheme {
  val recording =
    RecordingEntity("1", ActivityType.RUN, 0, distanceM = 4630.0, movingMs = 1_500_000, updatedAtMs = 0)
  Surface { IdleScreen(recording, Readiness(), gpsAccuracyM = 38f, xiaomi = false) }
}

@Preview(name = "merekam", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun RecordingPreview() = LopaTheme { Surface { RunningScreen(previewRun) } }

@Preview(name = "dijeda", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun PausedPreview() = LopaTheme {
  Surface { RunningScreen(previewRun.copy(status = RunStatus.PAUSED)) }
}

@Preview(name = "otomatis", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun AutoPausedPreview() = LopaTheme {
  Surface { RunningScreen(previewRun.copy(status = RunStatus.AUTO_PAUSED)) }
}

@Preview(name = "langkah", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun StepDistancePreview() = LopaTheme {
  Surface { RunningScreen(previewRun.copy(signal = GpsSignal.LOST, distanceFromSteps = true)) }
}

private val previewRun =
  RunState(
    status = RunStatus.RECORDING,
    distanceM = 3460.0,
    movingMs = 1_136_000,
    avgPaceSecPerKm = 328,
    accuracyM = 4f,
    signal = GpsSignal.GOOD,
    steps = 3_120,
    splits = listOf(Split(1, 340_000), Split(2, 332_000), Split(3, 321_000)),
    kilometre = CurrentKilometre(km = 4, meters = 460.0, paceSecPerKm = 312),
  )
