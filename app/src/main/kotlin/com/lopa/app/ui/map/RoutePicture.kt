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
import androidx.compose.ui.draw.drawBehind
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
import com.lopa.app.route.Padding
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.frameOf
import com.lopa.app.route.lines
import com.lopa.app.ui.kilo.drawMarker
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.snapshotter.MapSnapshotter

/** A still map with the whole route on it, and Kilo where it ended. */
@Composable
fun RoutePicture(
  route: List<RoutePoint>,
  activity: ActivityType,
  modifier: Modifier = Modifier,
  padding: Padding = Padding(top = 32f, side = 32f, bottom = 32f),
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
        val end = route.last().let { frame.place(it.lat, it.lon) }
        onDrawBehind {
          if (map != null) {
            drawImage(
              map.asImageBitmap(),
              dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            )
          }
          lines.forEach { it.draw(this, 7.dp.toPx()) }
          val side = 48.dp.toPx()
          translate(
            end.x * size.width / frame.width - side / 2,
            end.y * size.height / frame.height - side / 2,
          ) {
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

private class RouteLine(val path: Path, val color: Color) {
  fun draw(scope: DrawScope, width: Float) =
    scope.drawPath(
      path,
      color,
      style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

/** The route in short pieces that glow up from the start to the end. */
private fun routeLines(
  route: List<RoutePoint>,
  frame: MapFrame,
  width: Float,
  height: Float,
  activity: ActivityType,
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
        val path = Path()
        path.moveTo(spots[from].x, spots[from].y)
        for (i in from + 1..minOf(from + piece, spots.lastIndex)) path.lineTo(spots[i].x, spots[i].y)
        RouteLine(path, glow(activity, (drawn + from).toFloat() / route.size))
      }
    drawn += spots.size
    pieces
  }
}

private const val PIECES = 40

private fun glow(activity: ActivityType, progress: Float): Color {
  val colors =
    if (activity == ActivityType.RUN) listOf(Palette.slow, Palette.red, Palette.run, Palette.amber)
    else listOf(lerp(Palette.mapLand, Palette.walk, .55f), Palette.walk)
  val at = progress.coerceIn(0f, 1f) * (colors.size - 1)
  val index = at.toInt().coerceAtMost(colors.size - 2)
  return lerp(colors[index], colors[index + 1], at - index)
}

/** The map behind the route. Null while it loads, and when it cannot load without internet. */
@Composable
private fun mapPicture(frame: MapFrame): Bitmap? {
  if (LocalInspectionMode.current) return null
  val context = LocalContext.current
  val density = LocalDensity.current.density
  val picture by
    produceState(pictures[frame], frame, density) {
      if (value == null) value = takePicture(context, frame, density)?.also { pictures.put(frame, it) }
    }
  return picture
}

private suspend fun takePicture(context: Context, frame: MapFrame, density: Float): Bitmap? =
  suspendCancellableCoroutine { waiting ->
    val style = MapStyle.load(context)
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
  object : LruCache<MapFrame, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: MapFrame, value: Bitmap) = value.byteCount
  }
