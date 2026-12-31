package com.lopa.app.ui.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.Effort
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDuration
import com.lopa.app.progress.HeldRecord
import com.lopa.app.progress.recordsOf
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.progress.nameOf
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette

/** The record this run holds, with Kilo cheering for it. */
@Composable
internal fun RecordCard(record: HeldRecord) {
  val gainSec = record.beforeMs?.let { it / 1000 - record.movingMs / 1000 }?.toInt()
  Box(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.run)
      .heightIn(min = 104.dp)
  ) {
    Column(
      Modifier.align(Alignment.CenterStart).padding(start = 20.dp, end = 112.dp, top = 16.dp, bottom = 16.dp),
      Arrangement.spacedBy(4.dp),
    ) {
      Text(
        stringResource(R.string.record_time, nameOf(record.distance), formatDuration(record.movingMs)),
        color = Palette.onBright,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        if (gainSec == null) stringResource(R.string.first_over_distance)
        else stringResource(R.string.faster_than_old_record, gainSec),
        color = Palette.onBright,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    Kilo(
      KiloPose.CHEERING,
      Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 6.dp).size(110.dp),
    )
  }
}

/** The fastest stretch of this run over every distance it reached, next to the record. */
@Composable
internal fun BestParts(recording: RecordingEntity, efforts: List<Effort>) {
  val own = efforts.filter { it.recordingId == recording.id }.sortedBy { it.distance }
  val records = recordsOf(efforts)
  val restMs = (recording.endedAtMs ?: 0) - recording.startedAtMs - recording.movingMs
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 16.dp)
  ) {
    Text(
      stringResource(R.string.best_parts),
      Modifier.semantics { heading() },
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    own.forEach { effort ->
      val record = records.getValue(effort.distance)
      val held = record.recordingId == recording.id
      Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          nameOf(effort.distance),
          Modifier.width(92.dp),
          color = Palette.text,
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          if (held) stringResource(R.string.record_new)
          else stringResource(R.string.record_stays, formatDuration(record.movingMs)),
          Modifier.weight(1f),
          color = if (held) Palette.amber else Palette.textSecond,
          style = MaterialTheme.typography.bodyLarge,
        )
        Text(
          formatDuration(effort.movingMs),
          color = if (held) Palette.amber else Palette.text,
          style = Numbers.small,
        )
      }
    }
    if (restMs >= SHORTEST_REST_MS) {
      Text(
        stringResource(R.string.rest_not_counted, formatDuration(restMs)),
        Modifier.padding(top = 4.dp),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

private const val SHORTEST_REST_MS = 10_000L
