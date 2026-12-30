package com.lopa.app.ui.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.Split
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatFullDate
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.history.PaceBar
import com.lopa.app.history.paceBars
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.theme.LopaTheme
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

@Composable
fun DetailRoute(id: String, onBack: () -> Unit, onEdit: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  WithRecording(id, onGone = onBack) { recording ->
    val splits by produceState<List<Split>?>(null, id) { value = app.store.splits(id) }
    DetailScreen(
      recording,
      splits?.let { paceBars(it, recording.distanceM, recording.movingMs) }.orEmpty(),
      onBack = onBack,
      onEdit = onEdit,
      onDelete = { scope.launch { app.store.delete(id) } },
    )
  }
}

@Composable
private fun DetailScreen(
  recording: RecordingEntity,
  bars: List<PaceBar>,
  onBack: () -> Unit = {},
  onEdit: () -> Unit = {},
  onDelete: () -> Unit = {},
) {
  var confirming by rememberSaveable { mutableStateOf(false) }
  val name = nameOf(recording)
  Column(
    Modifier.fillMaxSize()
      .verticalScroll(rememberScrollState())
      .safeDrawingPadding()
      .padding(horizontal = 20.dp, vertical = 8.dp),
    Arrangement.spacedBy(24.dp),
  ) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
      TextButton(onBack) { Text(stringResource(R.string.back)) }
      Row {
        TextButton(onEdit) { Text(stringResource(R.string.edit)) }
        TextButton({ confirming = true }) {
          Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
        }
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(name, style = MaterialTheme.typography.headlineMedium)
      Text(formatFullDate(recording.startedAtMs, LocalDate.now(), ZoneId.systemDefault()))
      recording.feel?.let { Text(stringResource(R.string.felt, stringResource(labelOf(it)))) }
    }
    Numbers(recording)
    if (bars.any { it.km != null }) PaceChart(bars)
    Text(
      stringResource(R.string.recording_check, recording.pointCount, recording.longestGapMs / 1000),
      style = MaterialTheme.typography.bodySmall,
    )
  }
  if (confirming) {
    Confirm(
      title = stringResource(R.string.delete_question, name),
      text = R.string.delete_warning,
      action = R.string.delete,
      onDismiss = { confirming = false },
      onConfirm = onDelete,
    )
  }
}

@Composable
private fun Numbers(recording: RecordingEntity) {
  val pace = formatPace(paceSecPerKm(recording.distanceM, recording.movingMs))
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val km = stringResource(R.string.kilometres, formatDistanceKm(recording.distanceM))
    Column {
      Text(stringResource(R.string.distance), style = MaterialTheme.typography.labelLarge)
      Text(km, style = MaterialTheme.typography.displayMedium)
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(32.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Number(R.string.time, formatDuration(recording.movingMs))
      Number(R.string.average, stringResource(R.string.pace_per_km, pace))
      Number(R.string.steps, formatCount(recording.steps))
    }
  }
}

@Composable
private fun Number(label: Int, value: String) {
  Column {
    Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
    Text(value, style = MaterialTheme.typography.headlineSmall)
  }
}

@Composable
private fun PaceChart(bars: List<PaceBar>) {
  Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.large) {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
      Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(R.string.pace_by_km), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.longer_is_faster), style = MaterialTheme.typography.bodySmall)
      }
      bars.forEach { PaceRow(it) }
    }
  }
}

@Composable
private fun PaceRow(bar: PaceBar) {
  val fastest = bar.fill == 1f
  Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    Text(bar.km?.toString() ?: formatDistanceKm(bar.meters), Modifier.widthIn(min = 36.dp))
    Box(Modifier.weight(1f)) {
      Box(
        Modifier.fillMaxWidth(bar.fill)
          .height(28.dp)
          .background(
            if (fastest) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.shapes.small,
          )
      )
    }
    Text(
      formatPace(bar.paceSecPerKm),
      Modifier.widthIn(min = 48.dp),
      textAlign = TextAlign.End,
      style = MaterialTheme.typography.titleMedium,
    )
  }
}

@Preview(name = "detail", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun DetailPreview() = LopaTheme(darkTheme = true) {
  val splits =
    listOf(340, 332, 325, 318, 321, 312, 306, 298).mapIndexed { i, s -> Split(i + 1, s * 1_000L) }
  Surface { DetailScreen(previewRun, paceBars(splits, 8_460.0, 2_552_000 + 140_000)) }
}

@Preview(name = "detail jalan", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun WalkDetailPreview() = LopaTheme(darkTheme = true) {
  val walk =
    previewRun.copy(activity = ActivityType.WALK, distanceM = 460.0, movingMs = 330_000, feel = null)
  Surface { DetailScreen(walk, paceBars(emptyList(), walk.distanceM, walk.movingMs)) }
}
