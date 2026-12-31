package com.lopa.app.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lopa.app.data.ActivityType
import com.lopa.app.route.MapFrame
import com.lopa.app.route.Moment
import com.lopa.app.route.Padding
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.frameOf
import com.lopa.app.route.lines
import com.lopa.app.ui.kilo.drawMarker
import com.lopa.app.ui.theme.Colors
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlin.coroutines.resume
import kotlinx.coroutines.cancel
import kotlinx.coroutines.suspendCancellableCoroutine
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.snapshotter.MapSnapshotter

/**
 * A still map with the whole route on it, and Kilo where it ended. While [replay] gives a moment,
 * Kilo is there, and only the route until then has its colours.
 */
@Composable
fun RoutePicture(
  route: List<RoutePoint>,
  activity: ActivityType,
  modifier: Modifier = Modifier,
  padding: Padding = Padding(top = 32f, side = 32f, bottom = 32f),
  replay: () -> Moment? = { null },
) {
  BoxWithConstraints(modifier.background(Palette.mapLand)) {
    if (route.isEmpty() || maxWidth < 1.dp || maxHeight < 1.dp) return@BoxWithConstraints
    val width = maxWidth.value.toInt()
    val height = maxHeight.value.toInt()
    val frame =
      remember(route, width, height, padding) {
        frameOf(route, width.toFloat(), height.toFloat(), padding)
      }
    val map = mapPicture(frame)
    Spacer(
      Modifier.fillMaxSize().drawWithCache {
        val lines = routeLines(route, frame, size.width, size.height, activity)
        onDrawBehind {
          val moment = replay()
          val end = (moment?.spot ?: route.last()).let { frame.place(it.lat, it.lon) }
          val kilo = Offset(end.x * size.width / frame.width, end.y * size.height / frame.height)
          if (map != null) {
            drawImage(
              map.asImageBitmap(),
              dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            )
          }
          val wide = 7.dp.toPx()
          if (moment == null) {
            lines.forEach { it.draw(this, wide) }
          } else {
            lines.forEach { it.draw(this, wide, NOT_YET) }
            lines.forEach { it.drawUntil(this, wide, moment.after, kilo) }
          }
          val side = 48.dp.toPx()
          translate(kilo.x - side / 2, kilo.y - side / 2) {
            drawMarker(side, activity.color)
          }
        }
      }
    )
  }
}

/** Only the shape of the route, for a row in a list. */
@Composable
fun RouteShape(route: List<RoutePoint>, activity: ActivityType, size: Dp) {
  Spacer(
    Modifier.size(size).drawWithCache {
      val side = this.size.width / density
      val lines =
        if (route.isEmpty()) emptyList()
        else {
          val frame = frameOf(route, side, side, Padding(top = 12f, side = 12f, bottom = 12f))
          routeLines(route, frame, this.size.width, this.size.height, activity)
        }
      onDrawBehind { lines.forEach { it.draw(this, 3.dp.toPx()) } }
    }
  )
}

/** A piece of the route through [spots], of which the first one is number [from] of the route. */
internal class RouteLine(val spots: List<Offset>, val from: Int, val color: Color) {
  private val path = pathOf(spots)

  fun draw(scope: DrawScope, width: Float, alpha: Float = 1f) = scope.line(path, width, alpha)

  /** Only as far as point number [last], and from there to [tip]. */
  fun drawUntil(scope: DrawScope, width: Float, last: Int, tip: Offset) {
    if (last < from) return
    if (last >= from + spots.lastIndex) scope.line(path, width, 1f)
    else scope.line(pathOf(spots.take(last - from + 1) + tip), width, 1f)
  }

  private fun DrawScope.line(path: Path, width: Float, alpha: Float) =
    drawPath(path, color, alpha, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun pathOf(spots: List<Offset>) =
  Path().apply {
    spots.forEachIndexed { i, spot -> if (i == 0) moveTo(spot.x, spot.y) else lineTo(spot.x, spot.y) }
  }

private const val NOT_YET = .28f

/** The route in short pieces that glow up from the start to the end. */
internal fun routeLines(
  route: List<RoutePoint>,
  frame: MapFrame,
  width: Float,
  height: Float,
  activity: ActivityType,
  colors: Colors = Palette.colors,
): List<RouteLine> {
  val piece = (route.size / PIECES).coerceAtLeast(1)
  var drawn = 0
  return route.lines().flatMap { line ->
    val spots =
      line.map { point ->
        frame.place(point.lat, point.lon).let {
          Offset(it.x * width / frame.width, it.y * height / frame.height)
        }
      }
    val pieces =
      (0 until spots.size step piece).map { from ->
        val part = spots.subList(from, minOf(from + piece, spots.lastIndex) + 1)
        RouteLine(part, drawn + from, glow(activity, (drawn + from).toFloat() / route.size, colors))
      }
    drawn += spots.size
    pieces
  }
}

private const val PIECES = 40

/** From dull to bright, for how far along or how often. */
internal fun glow(activity: ActivityType, progress: Float, of: Colors = Palette.colors): Color {
  val colors =
    if (activity == ActivityType.RUN) listOf(of.slow, of.red, Palette.run, of.amber)
    else listOf(lerp(of.mapLand, Palette.walk, .55f), Palette.walk)
  val at = progress.coerceIn(0f, 1f) * (colors.size - 1)
  val index = at.toInt().coerceAtMost(colors.size - 2)
  return lerp(colors[index], colors[index + 1], at - index)
}

/** The map behind the route. Null while it loads, and when it cannot load without internet. */
@Composable
internal fun mapPicture(
  frame: MapFrame,
  density: Float = LocalDensity.current.density,
  light: Boolean = Palette.isLight,
): Bitmap? {
  if (LocalInspectionMode.current) return null
  val context = LocalContext.current
  val picture by
    produceState(pictures[frame to light], frame, density, light) {
      value = pictures[frame to light]
      if (value == null) {
        value = takePicture(context, frame, density, light)?.also { pictures.put(frame to light, it) }
      }
    }
  return picture
}

private suspend fun takePicture(
  context: Context,
  frame: MapFrame,
  density: Float,
  light: Boolean,
): Bitmap? =
  suspendCancellableCoroutine { waiting ->
    val style = MapStyle.load(context, light)
    val camera =
      CameraPosition.Builder()
        .target(LatLng(frame.centreLat, frame.centreLon))
        .zoom(frame.zoom)
        .build()
    val snapshotter =
      MapSnapshotter(
        context.applicationContext,
        MapSnapshotter.Options(frame.width.toInt(), frame.height.toInt())
          .withPixelRatio(density)
          .withStyleBuilder(style)
          .withCameraPosition(camera)
          .withLogo(false)
          .withAttribution(false),
      )
    waiting.invokeOnCancellation { snapshotter.cancel() }
    snapshotter.start(
      { if (waiting.isActive) waiting.resume(it.bitmap) },
      { if (waiting.isActive) waiting.resume(null) },
    )
  }

/** The last few pictures, so going back to a screen does not draw the map again. */
private val pictures =
  object : LruCache<Pair<MapFrame, Boolean>, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: Pair<MapFrame, Boolean>, value: Bitmap) = value.byteCount
  }
