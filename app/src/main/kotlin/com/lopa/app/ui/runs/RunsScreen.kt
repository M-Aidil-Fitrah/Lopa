package com.lopa.app.ui.runs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.ui.theme.LopaTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun RunsRoute(onBack: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  recordings?.let { RunsScreen(it, onBack) }
}

@Composable
private fun RunsScreen(recordings: List<RecordingEntity>, onBack: () -> Unit) {
  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
      Text(stringResource(R.string.recordings), style = MaterialTheme.typography.headlineMedium)
      TextButton(onBack) { Text(stringResource(R.string.back)) }
    }
    if (recordings.isEmpty()) Text(stringResource(R.string.no_recordings))
    LazyColumn {
      items(recordings, key = { it.id }) { recording ->
        Recording(recording)
        HorizontalDivider()
      }
    }
  }
}

@Composable
private fun Recording(recording: RecordingEntity) {
  val activity = if (recording.activity == ActivityType.RUN) R.string.run else R.string.walk
  val pace = paceSecPerKm(recording.distanceM, recording.movingMs)
  Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(4.dp)) {
    Text(
      "${stringResource(activity)}, ${formatStart(recording.startedAtMs)}",
      style = MaterialTheme.typography.labelLarge,
    )
    Text(
      stringResource(
        R.string.recording_numbers,
        formatDistanceKm(recording.distanceM),
        formatDuration(recording.movingMs),
        formatPace(pace),
      ),
      style = MaterialTheme.typography.titleLarge,
    )
    Text(
      stringResource(
        R.string.recording_check,
        recording.pointCount,
        recording.longestGapMs / 1000,
        recording.steps,
      ),
      style = MaterialTheme.typography.bodySmall,
    )
  }
}

private val startFormat = DateTimeFormatter.ofPattern("EEE d MMM, HH.mm", Locale.forLanguageTag("id"))

private fun formatStart(ms: Long): String =
  startFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Preview(name = "rekaman", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun RunsPreview() = LopaTheme {
  Surface {
    RunsScreen(
      listOf(
        RecordingEntity("1", ActivityType.RUN, 1_798_600_000_000, 1, 8020.0, 2_563_000, 2_560, 3_000, 7_100, 0),
        RecordingEntity("2", ActivityType.WALK, 1_798_500_000_000, 1, 2140.0, 1_500_000, 1_498, 12_000, 2_900, 0),
      ),
      onBack = {},
    )
  }
}
