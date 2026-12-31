package com.lopa.app.ui.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.Lap
import com.lopa.app.data.LapKind
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filter

/** The parts of a session of intervals, or the laps marked by hand. */
@Composable
internal fun LapsCard(laps: List<Lap>) {
  val planned = laps.any { it.kind == LapKind.REPEAT }
  val fastest =
    laps
      .filter { it.kind == LapKind.REPEAT || it.kind == LapKind.MARKED }
      .takeIf { it.size > 1 }
      ?.minByOrNull { it.movingMs / it.distanceM.coerceAtLeast(1.0) }
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 16.dp)
  ) {
    Text(
      stringResource(if (planned) R.string.interval else R.string.laps),
      Modifier.padding(bottom = 4.dp).semantics { heading() },
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    var repeat = 0
    laps.forEachIndexed { index, lap ->
      if (lap.kind == LapKind.REPEAT) repeat++
      LapRow(
        when (lap.kind) {
          LapKind.WARM_UP -> stringResource(R.string.warm_up)
          LapKind.REPEAT -> stringResource(R.string.repeat_number, repeat)
          LapKind.REST -> stringResource(R.string.rest)
          LapKind.COOL_DOWN -> stringResource(R.string.cool_down)
          LapKind.MARKED -> stringResource(R.string.lap_number, index + 1)
        },
        lap,
        lap === fastest,
      )
    }
  }
}

@Composable
private fun LapRow(name: String, lap: Lap, fastest: Boolean) {
  val counts = lap.kind == LapKind.REPEAT || lap.kind == LapKind.MARKED
  Row(
    Modifier.fillMaxWidth()
      .heightIn(min = if (counts) 44.dp else 36.dp)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      name,
      Modifier.weight(1.5f),
      color = if (counts) Palette.text else Palette.textSecond,
      maxLines = 1,
      style = if (counts) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
    )
    val km = lap.distanceM >= 1_000
    Text(
      if (km) stringResource(R.string.kilometres, formatDistanceKm(lap.distanceM))
      else stringResource(R.string.metres, lap.distanceM.roundToInt()),
      Modifier.weight(1f),
      color = Palette.textSecond,
      maxLines = 1,
      textAlign = TextAlign.End,
      style = MaterialTheme.typography.bodyMedium,
    )
    val color = if (fastest) Palette.accentText else if (counts) Palette.text else Palette.textSecond
    val style = if (counts) Numbers.small else MaterialTheme.typography.bodyMedium
    Text(
      formatDuration(lap.movingMs),
      Modifier.weight(1f),
      color = color,
      maxLines = 1,
      textAlign = TextAlign.End,
      style = style,
    )
    Text(
      if (lap.kind == LapKind.REST) "" else formatPace(paceSecPerKm(lap.distanceM, lap.movingMs)),
      Modifier.weight(1f),
      color = color,
      maxLines = 1,
      textAlign = TextAlign.End,
      style = style,
    )
  }
}

internal val previewLaps =
  buildList {
    add(Lap(LapKind.WARM_UP, 1_000.0, 355_000))
    listOf(115, 117, 116, 114, 117, 113).forEachIndexed { index, seconds ->
      if (index > 0) add(Lap(LapKind.REST, 92.0, 90_000))
      add(Lap(LapKind.REPEAT, 400.0, seconds * 1_000L))
    }
    add(Lap(LapKind.COOL_DOWN, 1_000.0, 371_000))
  }
