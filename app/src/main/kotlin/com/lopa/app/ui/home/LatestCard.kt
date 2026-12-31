package com.lopa.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.formatRowDate
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.route.Padding
import com.lopa.app.route.RoutePoint
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.map.RoutePicture
import com.lopa.app.ui.parts.Figure
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.glass
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.recording.nameOf
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneId

/** The last run or walk: its route on the map, with the figures on glass over it. */
@Composable
internal fun Latest(
  recording: RecordingEntity,
  today: LocalDate,
  zone: ZoneId,
  route: List<RoutePoint>?,
  onOpen: () -> Unit,
) {
  Column(
    Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp),
    Arrangement.spacedBy(12.dp),
  ) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
      Text(
        nameOf(recording),
        Modifier.weight(1f).alignByBaseline(),
        color = Palette.text,
        maxLines = 1,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        formatRowDate(recording.startedAtMs, today, zone, stringResource(R.string.today)),
        Modifier.alignByBaseline(),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    val card =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(28.dp))
        .background(Palette.surface)
        .clickable(onClick = onOpen)
    if (route.isNullOrEmpty()) {
      LatestFigures(recording, card.padding(16.dp))
    } else {
      val glass = rememberGlassSource()
      Box(card) {
        RoutePicture(
          route,
          recording.activity,
          Modifier.fillMaxWidth().height(404.dp).behindGlass(glass),
          Padding(top = 108f, side = 44f, bottom = 48f),
        )
        LatestFigures(
          recording,
          Modifier.padding(12.dp).glass(glass, 22.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        )
        MapCredit(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp, vertical = 10.dp))
      }
    }
  }
}

@Composable
private fun LatestFigures(recording: RecordingEntity, modifier: Modifier) {
  val walk = recording.activity == ActivityType.WALK
  Row(modifier.fillMaxWidth()) {
    val one = Modifier.weight(1f)
    Figure(
      stringResource(R.string.distance),
      formatDistanceKm(recording.distanceM),
      one,
      stringResource(R.string.km),
      Numbers.small,
    )
    Figure(stringResource(R.string.time), formatDuration(recording.movingMs), one, style = Numbers.small)
    Figure(
      stringResource(if (walk) R.string.steps else R.string.pace),
      if (walk) formatCount(recording.steps)
      else formatPace(paceSecPerKm(recording.distanceM, recording.movingMs)),
      one,
      if (walk) null else stringResource(R.string.per_km),
      Numbers.small,
    )
  }
}
