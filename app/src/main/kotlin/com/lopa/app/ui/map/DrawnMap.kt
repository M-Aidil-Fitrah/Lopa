package com.lopa.app.ui.map

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lopa.app.route.MapFrame
import com.lopa.app.route.Padding
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.frameOf
import com.lopa.app.route.lines
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.typography
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.has
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.sum
import org.maplibre.android.style.expressions.Expression.toColor
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.lineBlur
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineSortKey
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** A line on the map. A [hot] one glows, and later ones lie on top of earlier ones. */
data class MapLine(
  val route: List<RoutePoint>,
  val color: Color,
  val width: Dp = 7.dp,
  val hot: Boolean = false,
)

/** Something at one place on the map. */
sealed interface MapMark {
  val spot: RoutePoint

  /** A numbered stop. The [last] one is where the next tap goes on from. */
  data class Stop(override val spot: RoutePoint, val number: Int, val last: Boolean) : MapMark

  /** The end of a measured line. */
  data class Dot(override val spot: RoutePoint, val last: Boolean) : MapMark

  /** A few words, a little to the right of the spot. */
  data class Words(override val spot: RoutePoint, val text: String) : MapMark
}

/** What the map shows. */
@Stable
class DrawnMapState {
  internal class Wish(val route: List<RoutePoint>, val at: RoutePoint?, val glide: Boolean)

  internal var wish by mutableStateOf<Wish?>(null)

  /** Shows all of [route]. */
  fun show(route: List<RoutePoint>, glide: Boolean = true) {
    if (route.isNotEmpty()) wish = Wish(route, null, glide)
  }

  /** Goes to one place, close enough to see the streets. */
  fun goTo(place: RoutePoint, glide: Boolean = true) {
    wish = Wish(emptyList(), place, glide)
  }
}

/** A map to move around in, with lines and marks on it. [top] and [bottom] lie under other things. */
@Composable
fun DrawnMap(
  lines: List<MapLine>,
  state: DrawnMapState,
  modifier: Modifier = Modifier,
  marks: List<MapMark> = emptyList(),
  top: Dp = 0.dp,
  bottom: Dp = 0.dp,
  onTap: ((RoutePoint) -> Unit)? = null,
) {
  val measurer = rememberTextMeasurer(32)
  if (LocalInspectionMode.current) {
    DrawnStandIn(lines, marks, state, measurer, modifier, top, bottom)
    return
  }
  val density = LocalDensity.current
  val light = Palette.isLight
  val view = key(light) { rememberMapView() }
  var map by remember { mutableStateOf<Drawing?>(null) }
  val tapped by rememberUpdatedState(onTap)
  DisposableEffect(view) {
    var gone = false
    view.getMapAsync { ready ->
      if (gone) return@getMapAsync
      ready.uiSettings.isRotateGesturesEnabled = false
      ready.uiSettings.isTiltGesturesEnabled = false
      ready.addOnMapClickListener {
        tapped?.invoke(RoutePoint(0, it.latitude, it.longitude))
        tapped != null
      }
      ready.setStyle(MapStyle.load(view.context)) { style ->
        if (!gone) map = Drawing(ready, style, density, measurer, view.context)
      }
    }
    onDispose {
      gone = true
      map = null
    }
  }
  val seen by animateFloatAsState(if (map != null && state.wish != null) 1f else 0f, tween(300))
  val moves = motionAllowed()
  BoxWithConstraints(modifier.background(Palette.mapLand)) {
    val width = maxWidth.value
    val height = maxHeight.value
    key(light) { AndroidView({ view }, Modifier.fillMaxSize().graphicsLayer { alpha = seen }) }
    LaunchedEffect(map, state.wish, width, height) {
      val wish = state.wish ?: return@LaunchedEffect
      map?.look(frameFor(wish, width, height, top, bottom), wish.glide && moves)
    }
  }
  LaunchedEffect(map, lines) { map?.show(lines) }
  LaunchedEffect(map, marks) { map?.mark(marks) }
}

private fun frameFor(
  wish: DrawnMapState.Wish,
  width: Float,
  height: Float,
  top: Dp,
  bottom: Dp,
): MapFrame {
  val room = Padding(top.value + 24, 32f, bottom.value + 24)
  val whole = frameOf(wish.route.ifEmpty { listOfNotNull(wish.at) }, width, height, room)
  return if (wish.at == null) whole else whole.copy(zoom = STREET_ZOOM)
}

private const val STREET_ZOOM = 15.0

/** The lines and marks on a map of the library. */
private class Drawing(
  private val map: MapLibreMap,
  private val style: Style,
  private val density: Density,
  private val measurer: TextMeasurer,
  context: Context,
) {
  private val screen = context.resources.displayMetrics.densityDpi
  private val lineSource = GeoJsonSource("drawn lines")
  private val markSource = GeoJsonSource("drawn marks")
  private val images = mutableSetOf<String>()

  init {
    style.addSource(lineSource)
    style.addSource(markSource)
    val round = arrayOf(lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND))
    style.addLayer(
      LineLayer("drawn glow", lineSource.id)
        .withFilter(has("hot"))
        .withProperties(
          *round,
          lineColor(Palette.red.toArgb()),
          lineWidth(sum(get("width"), literal(GLOW))),
          lineBlur(GLOW),
          lineOpacity(.55f),
        )
    )
    style.addLayer(
      LineLayer("drawn edge", lineSource.id)
        .withProperties(
          *round,
          lineColor(Palette.deep.toArgb()),
          lineWidth(sum(get("width"), literal(4))),
          lineOpacity(.6f),
        )
    )
    style.addLayer(
      LineLayer("drawn line", lineSource.id)
        .withProperties(
          *round,
          lineColor(toColor(get("color"))),
          lineWidth(get("width")),
          lineSortKey(get("order")),
        )
    )
    style.addLayer(
      SymbolLayer("drawn mark", markSource.id)
        .withProperties(
          iconImage(get("image")),
          iconAllowOverlap(true),
          iconIgnorePlacement(true),
          symbolSortKey(get("order")),
        )
    )
  }

  fun look(frame: MapFrame, glide: Boolean) {
    val there =
      CameraUpdateFactory.newLatLngZoom(LatLng(frame.centreLat, frame.centreLon), frame.zoom)
    if (glide) map.easeCamera(there, 600) else map.moveCamera(there)
  }

  fun show(lines: List<MapLine>) =
    lineSource.setGeoJson(
      FeatureCollection.fromFeatures(
        lines.flatMapIndexed { order, line ->
          line.route.lines().filter { it.size > 1 }.map { part ->
            val shape = LineString.fromLngLats(part.map { Point.fromLngLat(it.lon, it.lat) })
            Feature.fromGeometry(shape).apply {
              addStringProperty("color", "#%06X".format(line.color.toArgb() and 0xffffff))
              addNumberProperty("width", line.width.value)
              addNumberProperty("order", order)
              if (line.hot) addBooleanProperty("hot", true)
            }
          }
        }
      )
    )

  fun mark(marks: List<MapMark>) {
    val features =
      marks.mapIndexed { order, mark ->
        val image = mark.looks()
        if (images.add(image)) {
          val size = mark.size(measurer, density)
          style.addImage(
            image,
            picture(size.first, density, screen, size.second) { drawMark(mark, measurer) },
          )
        }
        Feature.fromGeometry(Point.fromLngLat(mark.spot.lon, mark.spot.lat)).apply {
          addStringProperty("image", image)
          addNumberProperty("order", order)
        }
      }
    markSource.setGeoJson(FeatureCollection.fromFeatures(features))
  }

  private companion object {
    const val GLOW = 20f
  }
}

/** The same for marks that look the same. */
private fun MapMark.looks(): String =
  when (this) {
    is MapMark.Stop -> "stop $number $last"
    is MapMark.Dot -> "dot $last"
    is MapMark.Words -> "words $text"
  }

private fun MapMark.size(measurer: TextMeasurer, density: Density): Pair<Dp, Dp> =
  when (this) {
    is MapMark.Stop -> if (last) 44.dp to 44.dp else 34.dp to 34.dp
    is MapMark.Dot -> if (last) 40.dp to 40.dp else 22.dp to 22.dp
    is MapMark.Words -> {
      val words = with(density) { measurer.measure(text, Numbers.small).size.width.toDp() } + 32.dp
      // The spot is in the middle, and the words are on its right side.
      (words + WORDS_AWAY) * 2 to 44.dp
    }
  }

private val WORDS_AWAY = 20.dp

private fun DrawScope.drawMark(mark: MapMark, measurer: TextMeasurer) {
  when (mark) {
    is MapMark.Stop -> {
      val back = if (mark.last) Palette.run else Palette.cream
      val edge = if (mark.last) Palette.cream else Palette.onBright
      drawCircle(edge)
      drawCircle(back, size.minDimension / 2 - 3.dp.toPx())
      val number =
        measurer.measure("${mark.number}", typography.titleMedium.copy(color = Palette.onBright))
      drawText(number, topLeft = center - Offset(number.size.width / 2f, number.size.height / 2f))
    }
    is MapMark.Dot -> {
      if (mark.last) {
        drawCircle(Palette.amber)
        drawCircle(Palette.mapLand, size.minDimension / 2 - 3.dp.toPx())
        drawCircle(Palette.cream, size.minDimension / 2 - 6.dp.toPx())
        drawCircle(Palette.amber, size.minDimension / 2 - 9.dp.toPx())
      } else {
        drawCircle(Palette.deep)
        drawCircle(Palette.cream, size.minDimension / 2 - 4.dp.toPx())
      }
    }
    is MapMark.Words -> {
      val left = size.width / 2 + WORDS_AWAY.toPx()
      val box = Size(size.width - left, size.height)
      val round = CornerRadius(size.height / 2)
      drawRoundRect(Palette.glass, Offset(left, 0f), box, round, alpha = .92f)
      drawRoundRect(
        Palette.lane,
        Offset(left + .5.dp.toPx(), .5.dp.toPx()),
        Size(box.width - 1.dp.toPx(), box.height - 1.dp.toPx()),
        round,
        style = Stroke(1.dp.toPx()),
      )
      val words = measurer.measure(mark.text, Numbers.small.copy(color = Palette.text))
      drawText(
        words,
        topLeft = Offset(left + 16.dp.toPx(), (size.height - words.size.height) / 2),
      )
    }
  }
}

/** Draws [line] in a picture of [frame], as wide as this scope. */
internal fun DrawScope.drawMapLine(line: MapLine, frame: MapFrame) {
  val scale = size.width / frame.width
  line.route.lines().filter { it.size > 1 }.forEach { part ->
    val path = Path()
    part.forEachIndexed { i, point ->
      val at = frame.place(point.lat, point.lon)
      if (i == 0) path.moveTo(at.x * scale, at.y * scale) else path.lineTo(at.x * scale, at.y * scale)
    }
    fun draw(color: Color, width: Float, alpha: Float = 1f) =
      drawPath(path, color, alpha, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val width = line.width.toPx()
    if (line.hot) for (i in 4 downTo 1) draw(Palette.red, width + i * 5.dp.toPx(), .13f)
    draw(Palette.deep, width + 4.dp.toPx(), .6f)
    draw(line.color, width)
  }
}

/** The drawing without a map, for where the library cannot run. */
@Composable
private fun DrawnStandIn(
  lines: List<MapLine>,
  marks: List<MapMark>,
  state: DrawnMapState,
  measurer: TextMeasurer,
  modifier: Modifier,
  top: Dp,
  bottom: Dp,
) {
  BoxWithConstraints(modifier.background(Palette.mapLand)) {
    val width = maxWidth.value
    val height = maxHeight.value
    val wish = state.wish
    Spacer(
      Modifier.fillMaxSize().drawBehind {
        drawStreets()
        if (wish == null) return@drawBehind
        val frame = frameFor(wish, width, height, top, bottom)
        lines.forEach { drawMapLine(it, frame) }
        marks.forEach { mark ->
          val at = frame.place(mark.spot.lat, mark.spot.lon)
          val (wide, high) = mark.size(measurer, this)
          val room = Size(wide.toPx(), high.toPx())
          translate(at.x * density - room.width / 2, at.y * density - room.height / 2) {
            // A scope of its own, because a mark fills what it is given.
            val whole = drawContext.size
            drawContext.size = room
            drawMark(mark, measurer)
            drawContext.size = whole
          }
        }
      }
    )
  }
}
