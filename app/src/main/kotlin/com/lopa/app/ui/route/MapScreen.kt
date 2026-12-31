package com.lopa.app.ui.route

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatMonth
import com.lopa.app.format.formatWholeKm
import com.lopa.app.route.HeatLine
import com.lopa.app.route.RoutePlan
import com.lopa.app.route.Track
import com.lopa.app.ui.MainScreen
import com.lopa.app.ui.map.DrawnMap
import com.lopa.app.ui.map.DrawnMapState
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.map.MapLine
import com.lopa.app.ui.map.glow
import com.lopa.app.ui.parts.NAV_BAR_SPACE
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.Segments
import com.lopa.app.ui.parts.Tab
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.label
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.recording.previewRoute
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull

/** Everywhere the runner has been, and the way to new routes. */
@Composable
fun MapRoute(onDraw: () -> Unit, onMeasure: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val tracks = app.tracks.all.collectAsStateWithLifecycle(null).value ?: return
  var only by rememberSaveable { mutableStateOf<ActivityType?>(null) }
  val heat by produceState(emptyList<HeatLine>(), tracks, only) { value = app.tracks.heat(tracks, only) }
  val map = rememberMapAt(tracks.firstOrNull()?.route, remember { app.location.lastPlace() })
  MapScreen(tracks, heat, only, map, { only = it }, rememberGoToMe(map), onDraw, onMeasure)
}

@Composable
private fun MapScreen(
  tracks: List<Track>,
  heat: List<HeatLine>,
  only: ActivityType?,
  map: DrawnMapState,
  onOnly: (ActivityType?) -> Unit = {},
  onMe: () -> Unit = {},
  onDraw: () -> Unit = {},
  onMeasure: () -> Unit = {},
) {
  val glass = rememberGlassSource()
  var panel by remember { mutableIntStateOf(0) }
  val lines =
    remember(heat, only) {
      heat.map {
        val color = glow(only ?: ActivityType.RUN, it.share)
        MapLine(it.route, color, 4.dp + 5.dp * it.share, hot = it.share > HOT && only != ActivityType.WALK)
      }
    }
  Box(Modifier.fillMaxSize()) {
    DrawnMap(
      lines,
      map,
      Modifier.fillMaxSize().behindGlass(glass),
      top = 104.dp,
      bottom = with(LocalDensity.current) { panel.toDp() },
    )
    Row(
      Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
      Arrangement.SpaceBetween,
      Alignment.CenterVertically,
    ) {
      val kinds = listOf(null) + ActivityType.entries
      Segments(
        kinds.map { stringResource(it?.label ?: R.string.all) },
        kinds.indexOf(only),
        { onOnly(kinds[it]) },
        Modifier.width(262.dp),
        glass = glass,
      )
      RoundButton(R.drawable.ic_gps, stringResource(R.string.to_my_place), onMe, glass = glass)
    }
    Column(
      Modifier.align(Alignment.BottomCenter)
        .onSizeChanged { panel = it.height }
        .navigationBarsPadding()
        .padding(bottom = NAV_BAR_SPACE - 12.dp),
      Arrangement.spacedBy(8.dp),
    ) {
      MapCredit(Modifier.padding(horizontal = 20.dp))
      MapPanel(glass) {
        Story(tracks.filter { only == null || it.activity == only }, only)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PanelButton(stringResource(R.string.draw_route), onDraw, R.drawable.ic_map)
          PanelButton(stringResource(R.string.measure), onMeasure, R.drawable.ic_flag)
        }
      }
    }
  }
}

/** Since when, how much, and what the colours mean. */
@Composable
private fun Story(tracks: List<Track>, only: ActivityType?) {
  if (tracks.isEmpty()) {
    Column(Modifier.padding(horizontal = 4.dp)) {
      Text(
        stringResource(R.string.no_tracks),
        color = Palette.text,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        stringResource(R.string.no_tracks_detail),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    return
  }
  val count =
    when {
      tracks.all { it.activity == ActivityType.RUN } -> R.string.runs_and_km
      tracks.all { it.activity == ActivityType.WALK } -> R.string.walks_and_km
      else -> R.string.times_and_km
    }
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    Arrangement.spacedBy(12.dp),
  ) {
    Text(
      stringResource(R.string.tracks_since, sinceMonth(tracks.last().startedAtMs)),
      Modifier.weight(1f).alignByBaseline(),
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    Text(
      stringResource(count, tracks.size, formatWholeKm(tracks.sumOf { it.distanceM })),
      Modifier.alignByBaseline(),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyLarge,
    )
  }
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    val quiet = MaterialTheme.typography.bodyMedium
    Text(stringResource(R.string.once), color = Palette.textSecond, style = quiet)
    val colors = remember(only) { List(4) { glow(only ?: ActivityType.RUN, it / 3f) } }
    Spacer(
      Modifier.weight(1f).height(8.dp).background(Brush.horizontalGradient(colors), CircleShape)
    )
    Text(stringResource(R.string.often), color = Palette.textSecond, style = quiet)
  }
}

/** "Oktober", or with the year when that is another one. */
internal fun sinceMonth(ms: Long, today: LocalDate = LocalDate.now()): String {
  val date = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
  return if (date.year == today.year) formatMonth(date) else "${formatMonth(date)} ${date.year}"
}

/** Roads used at least this often, compared with the most used one, glow. */
private const val HOT = .55f

@Preview(name = "peta", widthDp = 412, heightDp = 915)
@Composable
private fun MapPreview() = LopaTheme {
  val whole = RoutePlan(previewStops, onRoads = false, loop = true).route
  val heat =
    listOf(
      HeatLine(previewRoute.take(90), 0f),
      HeatLine(previewRoute.drop(89), .4f),
      HeatLine(whole.take(3), .7f),
      HeatLine(whole.drop(2), 1f),
    )
  val tracks =
    List(47) { Track("$it", ActivityType.RUN, 1_790_900_000_000, 4_810.0, 1_600_000, null, whole) }
  MainScreen(ActivityType.RUN, onRecord = {}, first = Tab.MAP) {
    MapScreen(tracks, heat, null, rememberMapAt(whole, null))
  }
}

@Preview(name = "peta kosong", widthDp = 375, heightDp = 834)
@Composable
private fun EmptyMapPreview() = LopaTheme {
  MainScreen(ActivityType.WALK, onRecord = {}, first = Tab.MAP) {
    MapScreen(emptyList(), emptyList(), ActivityType.WALK, rememberMapAt(null, null))
  }
}
