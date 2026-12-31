package com.lopa.app.ui.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.record.distanceM
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.intervalLength
import com.lopa.app.route.routeOf
import com.lopa.app.route.toText
import com.lopa.app.training.Intervals
import com.lopa.app.ui.map.DrawnMap
import com.lopa.app.ui.map.DrawnMapState
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.map.MapLine
import com.lopa.app.ui.map.MapMark
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.firstOrNull
import org.maplibre.android.style.expressions.Expression.sum

/** Measures straight lines, such as a stretch of road for intervals. */
@Composable
fun MeasureRoute(onIntervals: (Intervals) -> Unit, onClose: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val tracks = app.tracks.all.collectAsStateWithLifecycle(null).value ?: return
  val intervals by app.settings.intervals.value.collectAsStateWithLifecycle()
  var stops by
    rememberSaveable(stateSaver = Saver<List<RoutePoint>, String>({ it.toText() }, ::routeOf)) {
      mutableStateOf(emptyList())
    }
  val me = remember { app.location.lastPlace() }
  val map = rememberMapAt(stops.ifEmpty { if (me == null) tracks.firstOrNull()?.route else null }, me)
  MeasureScreen(
    stops,
    intervals.paceSecPerKm,
    map,
    onStops = { stops = it },
    onIntervals = { onIntervals(intervals.copy(repeatM = it)) },
    onClose = onClose,
  )
}

@Composable
private fun MeasureScreen(
  stops: List<RoutePoint>,
  paceSecPerKm: Int,
  map: DrawnMapState,
  onStops: (List<RoutePoint>) -> Unit = {},
  onIntervals: (Int) -> Unit = {},
  onClose: () -> Unit = {},
) {
  val glass = rememberGlassSource()
  var panel by remember { mutableIntStateOf(0) }
  val lengths = remember(stops) { stops.zipWithNext { a, b -> distanceM(a.lat, a.lon, b.lat, b.lon) } }
  val words = lengths.map { lengthText(it) }
  val marks =
    remember(stops, words) {
      val dots = stops.mapIndexed { i, stop -> MapMark.Dot(stop, i == stops.lastIndex) }
      val middles =
        stops.zipWithNext { a, b -> RoutePoint(0, (a.lat + b.lat) / 2, (a.lon + b.lon) / 2) }
      dots + middles.zip(words, MapMark::Words)
    }
  Box(Modifier.fillMaxSize()) {
    DrawnMap(
      remember(stops) { listOf(MapLine(stops, Palette.amber, 8.dp)) },
      map,
      Modifier.fillMaxSize().behindGlass(glass),
      marks,
      top = 104.dp,
      bottom = with(LocalDensity.current) { panel.toDp() },
      onTap = { onStops(stops + it) },
    )
    MapTitle(
      stringResource(R.string.measure),
      glass,
      onClose,
      { onStops(stops.dropLast(1)) }.takeIf { stops.isNotEmpty() },
    )
    Column(
      Modifier.align(Alignment.BottomCenter)
        .onSizeChanged { panel = it.height }
        .navigationBarsPadding()
        .padding(bottom = 12.dp),
      Arrangement.spacedBy(8.dp),
    ) {
      MapCredit(Modifier.padding(horizontal = 20.dp))
      MapPanel(glass) {
        val total = lengths.sum()
        val far = total >= 1_000
        val first = lengths.firstOrNull()?.roundToInt()
        PanelFigure(
          if (far) formatDistanceKm(total) else "${total.roundToInt()}",
          stringResource(if (far) R.string.km else R.string.m),
          when {
            first == null -> stringResource(R.string.tap_for_measure)
            lengths.size == 1 -> stringResource(R.string.only_straight, first)
            else -> stringResource(R.string.first_straight, first)
          },
          first?.let {
            val time = formatDuration(it.toLong() * paceSecPerKm)
            stringResource(R.string.time_at_pace, time, formatPace(paceSecPerKm))
          },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PanelButton(
            stringResource(R.string.start_over),
            { onStops(emptyList()) },
            enabled = stops.isNotEmpty(),
          )
          PanelButton(
            stringResource(R.string.use_for_intervals),
            { lengths.firstOrNull()?.let { onIntervals(intervalLength(it)) } },
            color = Palette.run,
            enabled = lengths.isNotEmpty(),
          )
        }
      }
    }
  }
}

@Composable
private fun lengthText(meters: Double): String =
  if (meters < 1_000) stringResource(R.string.metres, meters.roundToInt())
  else stringResource(R.string.kilometres, formatDistanceKm(meters))

@Preview(name = "ukur jarak", widthDp = 412, heightDp = 915)
@Composable
private fun MeasurePreview() = LopaTheme {
  val stops =
    listOf(-6.2160 to 106.8000, -6.2196 to 106.8000, -6.22158 to 106.80025).map { (lat, lon) ->
      RoutePoint(0, lat, lon)
    }
  MeasureScreen(stops, 290, rememberMapAt(stops, null))
}

@Preview(name = "ukur jarak kosong", widthDp = 375, heightDp = 834)
@Composable
private fun NothingMeasuredPreview() = LopaTheme {
  MeasureScreen(emptyList(), 290, rememberMapAt(null, previewStops[0]))
}
