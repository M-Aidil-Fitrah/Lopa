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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatShortDay
import com.lopa.app.route.Padding
import com.lopa.app.route.RegularRoute
import com.lopa.app.route.Track
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.map.RoutePicture
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.TopShade
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.recording.previewRoute
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.map

/** One way that is taken again and again, and how fast it was every time. */
@Composable
fun RegularRouteRoute(id: String, onBack: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val routes = app.tracks.regular.collectAsStateWithLifecycle(null).value ?: return
  val route = routes.find { it.id == id }
  if (route == null) {
    // Its recordings were deleted.
    LaunchedEffect(Unit) { onBack() }
    return
  }
  RegularScreen(route, remember { LocalDate.now() }, onBack)
}

@Composable
private fun RegularScreen(route: RegularRoute, today: LocalDate, onBack: () -> Unit = {}) {
  val glass = rememberGlassSource()
  val scroll = rememberScrollState()
  Box(Modifier.fillMaxSize()) {
    Column(
      Modifier.fillMaxSize()
        .behindGlass(glass)
        .background(Palette.ground)
        .verticalScroll(scroll)
        .navigationBarsPadding()
    ) {
      Box(Modifier.fillMaxWidth().height(420.dp)) {
        RoutePicture(
          route.route,
          route.activity,
          Modifier.fillMaxSize(),
          Padding(top = 84f, side = 48f, bottom = 48f),
        )
        Spacer(
          Modifier.fillMaxSize()
            .background(Brush.verticalGradient(.86f to Color.Transparent, 1f to Palette.ground))
        )
        MapCredit(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 12.dp))
      }
      Column(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        Arrangement.spacedBy(16.dp),
      ) {
        Column {
          Text(
            nameOf(route),
            Modifier.semantics { heading() },
            color = Palette.text,
            style = MaterialTheme.typography.headlineMedium,
          )
          Text(
            stringResource(
              R.string.times_since,
              route.tracks.size,
              sinceMonth(route.tracks.first().startedAtMs, today),
              formatDistanceKm(route.distanceM),
            ),
            color = Palette.textSecond,
            style = MaterialTheme.typography.bodyLarge,
          )
        }
        Times(route, today)
        Compared(route, today)
      }
    }
    TopShade { (scroll.value / 160.dp.toPx()).coerceIn(0f, 1f) }
    Box(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
      RoundButton(R.drawable.ic_back, stringResource(R.string.back), onBack, glass = glass)
    }
  }
}

@Composable
private fun Times(route: RegularRoute, today: LocalDate) {
  val times = remember(route) { route.tracks.map { it.movingMs } }
  val measurer = rememberTextMeasurer()
  val quiet = MaterialTheme.typography.bodyMedium.copy(color = Palette.textSecond)
  val first = formatDuration(times.first())
  val last = formatDuration(times.last())
  val description = stringResource(R.string.times_from_to, first, last)
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 16.dp),
    Arrangement.spacedBy(8.dp),
  ) {
    Text(
      stringResource(R.string.travel_time),
      color = Palette.text,
      style = MaterialTheme.typography.titleMedium,
    )
    val color = route.activity.color
    Spacer(
      Modifier.fillMaxWidth()
        .height(112.dp)
        .clearAndSetSemantics { contentDescription = description }
        .drawBehind {
          val side = 9.dp.toPx()
          // The first time is written on the side that the line does not go to.
          val rises = times[1] > times[0]
          val label = measurer.measure(first, quiet)
          val words = label.size.height + 8.dp.toPx()
          val top = if (rises) side else words
          val bottom = if (rises) words else side
          val slowest = times.max()
          val range = (slowest - times.min()).coerceAtLeast(60_000)
          fun spot(i: Int) =
            Offset(
              side + (size.width - 2 * side) * i / times.lastIndex,
              top + (size.height - top - bottom) * (slowest - times[i]) / range,
            )
          val line = Path()
          times.indices.forEach { i ->
            spot(i).let { if (i == 0) line.moveTo(it.x, it.y) else line.lineTo(it.x, it.y) }
          }
          drawPath(line, color, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
          val start = spot(0).y
          drawText(label, topLeft = Offset(0f, if (rises) start + 8.dp.toPx() else start - words))
          drawCircle(color, side, spot(times.lastIndex))
          drawCircle(Palette.text, 4.dp.toPx(), spot(times.lastIndex))
        }
    )
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
      Text(formatShortDay(dayOf(route.tracks.first())), color = Palette.textSecond, style = quiet)
      val day = dayOf(route.last)
      Text(
        if (day == today) stringResource(R.string.today_time, last)
        else stringResource(R.string.date_time, formatShortDay(day), last),
        color = Palette.text,
        style = MaterialTheme.typography.titleSmall,
      )
    }
  }
}

/** The last time against the others. */
@Composable
private fun Compared(route: RegularRoute, today: LocalDate) {
  val last = route.last.movingMs
  val fastest = dayOf(route.fastest)
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 8.dp)
  ) {
    Against(
      stringResource(R.string.fastest),
      route.fastest.movingMs,
      if (fastest == today) stringResource(R.string.today).lowercase() else formatShortDay(fastest),
    )
    route.before?.let {
      Against(stringResource(R.string.time_before), it.movingMs, difference(it.movingMs, last))
    }
    Against(stringResource(R.string.average), route.averageMs, difference(route.averageMs, last))
  }
}

@Composable
private fun Against(label: String, ms: Long, note: String) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
  ) {
    val quiet = MaterialTheme.typography.bodyLarge
    Text(label, Modifier.width(100.dp), color = Palette.textSecond, maxLines = 1, style = quiet)
    Text(formatDuration(ms), color = Palette.text, style = Numbers.small)
    Text(
      note,
      Modifier.weight(1f),
      color = Palette.textSecond,
      textAlign = TextAlign.End,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/** How [ms] compares with the [last] time. */
@Composable
private fun difference(ms: Long, last: Long): String {
  // Of the seconds that are on screen, so that the sum is right.
  val seconds = ms / 1_000 - last / 1_000
  if (seconds == 0L) return stringResource(R.string.as_fast)
  val size =
    if (abs(seconds) < 60) stringResource(R.string.seconds, abs(seconds).toInt())
    else formatDuration(abs(seconds) * 1_000)
  return stringResource(if (seconds > 0) R.string.slower_by else R.string.faster_by, size)
}

private fun dayOf(track: Track): LocalDate =
  Instant.ofEpochMilli(track.startedAtMs).atZone(ZoneId.systemDefault()).toLocalDate()

private val previewDay = LocalDate.of(2026, 12, 18)

internal val previewRegular =
  RegularRoute(
    listOf(2784, 2766, 2772, 2740, 2726, 2731, 2706, 2699, 2712, 2684, 2604, 2563).mapIndexed { i, s ->
      val day = previewDay.minusWeeks(11L - i).atTime(5, 40).atZone(ZoneId.systemDefault())
      val start = day.toInstant().toEpochMilli()
      Track("$i", ActivityType.RUN, start, 8_020.0, s * 1_000L, "Putaran taman", previewRoute)
    }
  )

@Preview(name = "rute langganan", widthDp = 412, heightDp = 915)
@Composable
private fun RegularPreview() = LopaTheme { RegularScreen(previewRegular, previewDay) }

@Preview(name = "rute langganan sempit", widthDp = 360, heightDp = 915)
@Composable
private fun NarrowRegularPreview() = LopaTheme {
  RegularScreen(RegularRoute(previewRegular.tracks.reversed().map { it.copy(name = null, movingMs = it.movingMs * 2) }), previewDay)
}
