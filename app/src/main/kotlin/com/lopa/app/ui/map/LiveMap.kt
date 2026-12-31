package com.lopa.app.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.view.Gravity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lopa.app.data.ActivityType
import com.lopa.app.record.GpsPoint
import com.lopa.app.record.MAX_ACCURACY_M
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.headingOf
import com.lopa.app.route.lines
import com.lopa.app.ui.kilo.drawMarker
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/** Whether the map stays on the runner. Dragging the map stops that. */
@Stable
class LiveMapState {
  var following by mutableStateOf(true)
    internal set

  internal var wholeAsked by mutableIntStateOf(0)
    private set

  fun follow() {
    following = true
  }

  /** Steps back until the whole way fits, and stays there. */
  fun showWhole() {
    following = false
    wholeAsked++
  }
}

/**
 * The map around the runner, with the way so far. The runner is in the middle of what [top] and
 * [bottom] leave free, and [planned] is the route to follow. Until the
 * first [position] it shows [start], or no map at all.
 */
@Composable
fun LiveMap(
  route: List<RoutePoint>,
  position: GpsPoint?,
  activity: ActivityType,
  state: LiveMapState,
  modifier: Modifier = Modifier,
  start: GpsPoint? = null,
  top: Dp = 0.dp,
  bottom: Dp = 0.dp,
  planned: List<RoutePoint> = emptyList(),
) {
  if (LocalInspectionMode.current) {
    MapStandIn(position, activity, modifier, top, bottom)
    return
  }
  val density = LocalDensity.current
  val light = Palette.isLight
  val view = key(light) { rememberMapView() }
  var map by remember { mutableStateOf<RunnerMap?>(null) }
  val currentState by rememberUpdatedState(state)
  DisposableEffect(view, activity) {
    var gone = false
    view.getMapAsync { ready ->
      if (gone) return@getMapAsync
      ready.uiSettings.isRotateGesturesEnabled = false
      ready.uiSettings.isTiltGesturesEnabled = false
      ready.addOnCameraMoveStartedListener {
        if (it == REASON_API_GESTURE) currentState.following = false
      }
      ready.setStyle(MapStyle.load(view.context)) { style ->
        if (!gone) map = RunnerMap(ready, style, activity, density, view.context)
      }
    }
    onDispose {
      gone = true
      map = null
    }
  }
  val placed = map != null && (position ?: start) != null
  val seen by animateFloatAsState(if (placed) 1f else 0f, tween(300))
  Box(modifier.background(Palette.mapLand)) {
    key(light) { AndroidView({ view }, Modifier.fillMaxSize().graphicsLayer { alpha = seen }) }
  }

  LaunchedEffect(map, top, bottom) {
    with(density) { map?.keepFree(top.roundToPx(), bottom.roundToPx()) }
    if (position == null && start != null) map?.openAt(start)
  }
  LaunchedEffect(map, route) { map?.showRoute(route) }
  LaunchedEffect(map, planned) { map?.showPlanned(planned) }
  LaunchedEffect(map, state.wholeAsked) {
    if (state.wholeAsked > 0 && !state.following) map?.showWhole(route + planned)
  }
  val moves = motionAllowed()
  LaunchedEffect(map, position, state.following) {
    val target = position ?: return@LaunchedEffect
    map?.moveTo(target, headingOf(route), state.following, smooth = moves)
  }
}

/** The library's map view, started and stopped together with the screen. */
@Composable
internal fun rememberMapView(): MapView {
  val context = LocalContext.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val view =
    remember(context) {
      MapStyle.load(context)
      val options =
        MapLibreMapOptions.createFromAttributes(context)
          .textureMode(true)
          .compassEnabled(false)
          .logoEnabled(false)
          .attributionEnabled(false)
          .foregroundLoadColor(Palette.mapLand.toArgb())
      MapView(context, options).apply {
        setMaximumFps(30)
        foregroundGravity = Gravity.FILL
      }
    }
  DisposableEffect(lifecycle, view) {
    var reached = Lifecycle.State.INITIALIZED
    fun reach(target: Lifecycle.State) {
      while (reached < target) {
        reached =
          when (reached) {
            Lifecycle.State.INITIALIZED -> Lifecycle.State.CREATED.also { view.onCreate(null) }
            Lifecycle.State.CREATED -> Lifecycle.State.STARTED.also { view.onStart() }
            else -> Lifecycle.State.RESUMED.also { view.onResume() }
          }
      }
      while (reached > target && reached > Lifecycle.State.CREATED) {
        reached =
          if (reached == Lifecycle.State.RESUMED) Lifecycle.State.STARTED.also { view.onPause() }
          else Lifecycle.State.CREATED.also { view.onStop() }
      }
    }
    val observer = LifecycleEventObserver { _, event ->
      if (event != Lifecycle.Event.ON_DESTROY) reach(event.targetState)
    }
    lifecycle.addObserver(observer)
    onDispose {
      lifecycle.removeObserver(observer)
      reach(Lifecycle.State.CREATED)
      view.onDestroy()
    }
  }
  return view
}

/** The things Lopa draws on the map: the way, the runner, and how sure the GPS is. */
private class RunnerMap(
  private val map: MapLibreMap,
  style: Style,
  activity: ActivityType,
  density: Density,
  context: Context,
) {
  // Sending a long route to the map every second costs battery, so only its last part changes.
  private val plannedSource = GeoJsonSource("route planned")
  private val settledSource = GeoJsonSource("route settled")
  private val growingSource = GeoJsonSource("route growing")
  private val runnerSource = GeoJsonSource("runner")
  private val accuracySource = GeoJsonSource("accuracy")
  private val edge = with(density) { 40.dp.roundToPx() }

  /** The camera stepped back, so it has to come closer to follow again. */
  private var wide = false
  private val cone =
    SymbolLayer("runner heading", runnerSource.id)
      .withProperties(
        iconImage("cone"),
        iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
        iconAllowOverlap(true),
        iconIgnorePlacement(true),
        visibility(Property.NONE),
      )
  private var settledPoints = -1
  private var shown: LatLng? = null

  init {
    val screen = context.resources.displayMetrics.densityDpi
    style.addImage("cone", picture(144.dp, density, screen) { drawCone() })
    style.addImage("runner", picture(64.dp, density, screen) { drawMarker(size.width, activity.color) })
    listOf(accuracySource, plannedSource, settledSource, growingSource, runnerSource).forEach(style::addSource)
    style.addLayer(
      FillLayer("accuracy area", accuracySource.id)
        .withProperties(fillColor(Palette.amber.toArgb()), fillOpacity(.2f))
    )
    style.addLayer(
      LineLayer("accuracy edge", accuracySource.id)
        .withProperties(
          lineColor(Palette.amber.toArgb()),
          lineWidth(2f),
          lineDasharray(arrayOf(3f, 2.4f)),
        )
    )
    style.addLayer(
      LineLayer("route planned line", plannedSource.id)
        .withProperties(
          lineColor(Palette.strong.toArgb()),
          lineOpacity(.55f),
          lineWidth(6f),
          lineCap(Property.LINE_CAP_ROUND),
          lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    listOf("edge" to 11f, "line" to 7f).forEach { (part, width) ->
      listOf(settledSource, growingSource).forEach { source ->
        val color = if (part == "edge") Palette.onBright.copy(alpha = .6f) else activity.color
        style.addLayer(
          LineLayer("${source.id} $part", source.id)
            .withProperties(
              lineColor(color.toArgb()),
              lineWidth(width),
              lineCap(Property.LINE_CAP_ROUND),
              lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
      }
    }
    style.addLayer(cone)
    style.addLayer(
      SymbolLayer("runner face", runnerSource.id)
        .withProperties(iconImage("runner"), iconAllowOverlap(true), iconIgnorePlacement(true))
    )
  }

  fun keepFree(top: Int, bottom: Int) = map.setPadding(0, top, 0, bottom)

  fun openAt(start: GpsPoint) =
    map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(start.lat, start.lon), CLOSE_ZOOM))

  fun showPlanned(route: List<RoutePoint>) = plannedSource.setGeoJson(shapeOf(route))

  fun showRoute(route: List<RoutePoint>) {
    val settled = route.size / GROWING_POINTS * GROWING_POINTS
    if (settled != settledPoints) {
      settledPoints = settled
      settledSource.setGeoJson(shapeOf(route.subList(0, minOf(settled + 1, route.size))))
    }
    growingSource.setGeoJson(shapeOf(route.subList(settled, route.size)))
  }

  fun showWhole(way: List<RoutePoint>) {
    val spots = (way.map { LatLng(it.lat, it.lon) } + listOfNotNull(shown)).distinct()
    if (spots.size < 2) return
    wide = true
    val bounds = LatLngBounds.Builder().includes(spots).build()
    map.easeCamera(CameraUpdateFactory.newLatLngBounds(bounds, edge), 600)
  }

  suspend fun moveTo(target: GpsPoint, heading: Float?, follow: Boolean, smooth: Boolean) {
    val to = LatLng(target.lat, target.lon)
    val from = shown
    if (heading == null) {
      cone.setProperties(visibility(Property.NONE))
    } else {
      cone.setProperties(visibility(Property.VISIBLE), iconRotate(heading))
    }
    val unsure = target.accuracyM > MAX_ACCURACY_M
    accuracySource.setGeoJson(
      FeatureCollection.fromFeatures(
        if (unsure) listOf(circleAround(target)) else emptyList<Feature>()
      )
    )
    if (from == null) {
      show(to, follow, CLOSE_ZOOM)
    } else if (!smooth || from.distanceTo(to) > FAR_M) {
      show(to, follow)
    } else {
      Animatable(0f).animateTo(1f, tween(BETWEEN_POINTS_MS, easing = LinearEasing)) {
        show(
          LatLng(
            from.latitude + (to.latitude - from.latitude) * value,
            from.longitude + (to.longitude - from.longitude) * value,
          ),
          follow,
        )
      }
    }
  }

  private fun show(spot: LatLng, follow: Boolean, zoom: Double? = null) {
    shown = spot
    runnerSource.setGeoJson(Point.fromLngLat(spot.longitude, spot.latitude))
    if (!follow) return
    val closer = zoom ?: CLOSE_ZOOM.takeIf { wide }
    wide = false
    map.moveCamera(
      if (closer != null) CameraUpdateFactory.newLatLngZoom(spot, closer)
      else CameraUpdateFactory.newLatLng(spot)
    )
  }

  private companion object {
    const val GROWING_POINTS = 60
    const val CLOSE_ZOOM = 16.0
    const val BETWEEN_POINTS_MS = 950
    const val FAR_M = 60.0
  }
}

private fun shapeOf(route: List<RoutePoint>): FeatureCollection =
  FeatureCollection.fromFeatures(
    route.lines().filter { it.size > 1 }.map { line ->
      Feature.fromGeometry(LineString.fromLngLats(line.map { Point.fromLngLat(it.lon, it.lat) }))
    }
  )

private fun circleAround(point: GpsPoint): Feature {
  val north = point.accuracyM.coerceAtMost(WIDEST_M) / METRES_PER_DEGREE
  val east = north / cos(Math.toRadians(point.lat))
  val edge =
    (0..CORNERS).map {
      val angle = 2 * PI * it / CORNERS
      Point.fromLngLat(point.lon + east * sin(angle), point.lat + north * cos(angle))
    }
  return Feature.fromGeometry(Polygon.fromLngLats(listOf(edge)))
}

private const val METRES_PER_DEGREE = 111_320.0
private const val CORNERS = 48
private const val WIDEST_M = 300f

/** Draws an image for the map, [width] by [height]. */
internal fun picture(
  width: Dp,
  density: Density,
  dpi: Int,
  height: Dp = width,
  draw: DrawScope.() -> Unit,
): Bitmap {
  val across = with(density) { width.roundToPx() }
  val down = with(density) { height.roundToPx() }
  val image = ImageBitmap(across, down)
  CanvasDrawScope()
    .draw(density, LayoutDirection.Ltr, Canvas(image), Size(across.toFloat(), down.toFloat()), draw)
  return image.asAndroidBitmap().apply { setDensity(dpi) }
}

/** The light Kilo throws ahead. It points up, and the map turns it. */
private fun DrawScope.drawCone() {
  drawArc(
    Brush.radialGradient(
      0f to Palette.amber.copy(alpha = .75f),
      1f to Palette.amber.copy(alpha = .12f),
      center = center,
      radius = size.width / 2,
    ),
    startAngle = -120f,
    sweepAngle = 60f,
    useCenter = true,
  )
}

/** Stands in for the map where the library cannot run, such as in a preview. */
@Composable
private fun MapStandIn(
  position: GpsPoint?,
  activity: ActivityType,
  modifier: Modifier,
  top: Dp,
  bottom: Dp,
) {
  BoxWithConstraints(
    modifier.background(Palette.mapLand).drawBehind { drawStreets() }
  ) {
    if (position != null) {
      Box(
        Modifier.align(Alignment.TopCenter)
          .offset(y = top + (maxHeight - top - bottom) / 2 - 72.dp)
          .size(144.dp)
          .drawBehind {
            drawCone()
            val side = 64.dp.toPx()
            translate((size.width - side) / 2, (size.height - side) / 2) {
              drawMarker(side, activity.color)
            }
          }
      )
    }
  }
}

/** Something like a map, for where there is none. */
internal fun DrawScope.drawStreets() {
  for (i in -2..8) {
    val y = size.height * i / 6
    drawLine(Palette.mapRoad, Offset(0f, y), Offset(size.width, y + size.width * .3f), 6.dp.toPx())
    val x = size.width * i / 4
    drawLine(Palette.mapRoad, Offset(x, 0f), Offset(x - size.height * .2f, size.height), 5.dp.toPx())
  }
}
