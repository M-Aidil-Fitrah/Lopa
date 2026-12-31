package com.lopa.app.ui.route

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatPace
import com.lopa.app.route.FollowedRoute
import com.lopa.app.route.RoutePlan
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.SavedRoute
import com.lopa.app.route.routePlanOf
import com.lopa.app.route.toJson
import com.lopa.app.route.usualPace
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.map.DrawnMap
import com.lopa.app.ui.map.DrawnMapState
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.map.MapLine
import com.lopa.app.ui.map.MapMark
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.icon
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/** Draws a new route, or changes the one with [id]. */
@Composable
fun DrawRouteRoute(id: String?, onRecord: () -> Unit, onSaved: () -> Unit, onClose: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val saved by
    produceState<Pair<Boolean, SavedRoute?>>((id == null) to null, id) {
      value = true to app.routes.all.first().find { it.id == id }
    }
  val tracks = app.tracks.all.collectAsStateWithLifecycle(null).value ?: return
  val activity by app.settings.activity.collectAsStateWithLifecycle()
  val (loaded, start) = saved
  if (!loaded) return
  var plan by
    rememberSaveable(stateSaver = PlanSaver) {
      mutableStateOf(start?.plan ?: RoutePlan(loop = true))
    }
  LaunchedEffect(Unit) {
    snapshotFlow { plan.unknown.firstOrNull() }
      .filterNotNull()
      .collect { leg ->
        val way = app.roads.way(leg.from, leg.to)
        plan = plan.with(leg, way)
      }
  }
  val scope = rememberCoroutineScope()
  val me = remember { app.location.lastPlace() }
  val map = rememberMapAt(plan.route.ifEmpty { if (me == null) tracks.firstOrNull()?.route else null }, me)
  val usual = usualRouteName(plan.distanceM)
  val name = start?.name
  DrawScreen(
    plan,
    activity,
    remember(tracks, activity) { usualPace(tracks, activity, System.currentTimeMillis()) },
    map,
    name,
    changed = plan.stops != (start?.plan?.stops ?: emptyList<RoutePoint>()),
    onPlan = { plan = it },
    onTap = { spot ->
      plan = plan.copy(stops = plan.stops + spot)
      if (plan.onRoads) scope.launch { app.roads.snap(spot)?.let { plan = plan.move(spot, it) } }
    },
    onRecord = {
      app.settings.follow(FollowedRoute(name ?: usual, plan.route))
      onRecord()
    },
    onSave = {
      val done = plan
      // Saving goes on after this screen has closed.
      app.scope.launch { app.routes.save(id, it, done) }
      onSaved()
    },
    onClose = onClose,
  )
}

private val PlanSaver = Saver<RoutePlan, String>({ it.toJson() }, { routePlanOf(it) })

@Composable
private fun DrawScreen(
  plan: RoutePlan,
  activity: ActivityType,
  paceSecPerKm: Int,
  map: DrawnMapState,
  name: String? = null,
  changed: Boolean = false,
  onPlan: (RoutePlan) -> Unit = {},
  onTap: (RoutePoint) -> Unit = {},
  onRecord: () -> Unit = {},
  onSave: (String) -> Unit = {},
  onClose: () -> Unit = {},
) {
  val glass = rememberGlassSource()
  var panel by remember { mutableIntStateOf(0) }
  var naming by rememberSaveable { mutableStateOf(false) }
  var leaving by rememberSaveable { mutableStateOf(false) }
  val close = { if (changed && plan.stops.size > 1) leaving = true else onClose() }
  BackHandler(onBack = close)
  val marks =
    remember(plan.stops) {
      plan.stops.mapIndexed { i, stop -> MapMark.Stop(stop, i + 1, i == plan.stops.lastIndex) }
    }
  Box(Modifier.fillMaxSize()) {
    DrawnMap(
      remember(plan.route, activity) { listOf(MapLine(plan.route, activity.color, 8.dp)) },
      map,
      Modifier.fillMaxSize().behindGlass(glass),
      marks,
      top = 104.dp,
      bottom = with(LocalDensity.current) { panel.toDp() },
      onTap = onTap,
    )
    MapTitle(
      stringResource(R.string.draw_route),
      glass,
      close,
      { onPlan(plan.undo()) }.takeIf { plan.stops.isNotEmpty() },
    )
    Column(
      Modifier.align(Alignment.BottomCenter)
        .onSizeChanged { panel = it.height }
        .navigationBarsPadding()
        .padding(bottom = 12.dp),
      Arrangement.spacedBy(8.dp),
    ) {
      MapCredit(Modifier.align(Alignment.End).padding(horizontal = 20.dp))
      MapPanel(glass) {
        if (plan.legs.isEmpty()) {
          PanelFigure(
            formatDistanceKm(0.0),
            stringResource(R.string.km),
            stringResource(R.string.tap_for_route),
            null,
          )
        } else {
          PanelFigure(
            formatDistanceKm(plan.distanceM),
            stringResource(R.string.km),
            stringResource(R.string.about_minutes, minutesFor(plan.distanceM, paceSecPerKm)),
            when {
              plan.unknown.isNotEmpty() -> stringResource(R.string.finding_road)
              plan.isPartlyStraight -> stringResource(R.string.partly_straight)
              else -> stringResource(R.string.at_pace, formatPace(paceSecPerKm))
            },
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Tick(stringResource(R.string.follow_roads), plan.onRoads) {
            onPlan(plan.retry().copy(onRoads = it))
          }
          Tick(stringResource(R.string.back_to_start), plan.loop) { onPlan(plan.copy(loop = it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val ready = plan.legs.isNotEmpty() && plan.unknown.isEmpty()
          PanelButton(
            stringResource(if (activity == ActivityType.RUN) R.string.run_now else R.string.walk_now),
            onRecord,
            activity.icon,
            enabled = ready,
          )
          PanelButton(
            stringResource(R.string.save_route),
            { naming = true },
            color = activity.color,
            enabled = ready,
          )
        }
      }
    }
  }
  if (naming) {
    AskName(
      stringResource(R.string.route_name),
      name.orEmpty(),
      usualRouteName(plan.distanceM),
      { naming = false },
      onSave,
    )
  }
  if (leaving) {
    Confirm(
      stringResource(R.string.discard_route),
      R.string.discard_route_detail,
      R.string.discard,
      { leaving = false },
      onClose,
    )
  }
}

private fun minutesFor(meters: Double, paceSecPerKm: Int): Int =
  (meters / 1_000 * paceSecPerKm / 60).roundToInt().coerceAtLeast(1)

/** A choice that is ticked or not. */
@Composable
private fun RowScope.Tick(text: String, on: Boolean, onChange: (Boolean) -> Unit) {
  val color by animateColorAsState(if (on) Palette.text else Palette.textSecond)
  Row(
    Modifier.weight(1f)
      .clip(CircleShape)
      .background(QuietOnGlass)
      .toggleable(on, role = Role.Checkbox, onValueChange = onChange)
      .heightIn(min = 48.dp)
      .padding(horizontal = 12.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
  ) {
    if (on) LopaIcon(R.drawable.ic_check, 18.dp, Palette.accent)
    else Spacer(Modifier.size(18.dp).border(1.5.dp, Palette.lane, CircleShape))
    Text(text, color = color, style = MaterialTheme.typography.titleMedium)
  }
}

@Preview(name = "buat rute", widthDp = 412, heightDp = 915)
@Composable
private fun DrawPreview() = LopaTheme {
  val plan = RoutePlan(previewStops, onRoads = false, loop = true)
  DrawScreen(plan.copy(onRoads = true, ways = plan.legs.associateWith { listOf(it.from, it.to) }), ActivityType.RUN, 326, rememberMapAt(plan.route, null))
}

@Preview(name = "buat rute sebagian lurus", widthDp = 375, heightDp = 834)
@Composable
private fun PartlyStraightPreview() = LopaTheme {
  val plan = RoutePlan(previewStops.take(3))
  DrawScreen(plan.copy(ways = plan.legs.associateWith { null }), ActivityType.WALK, 720, rememberMapAt(plan.route, null))
}

@Preview(name = "buat rute kosong", widthDp = 375, heightDp = 834)
@Composable
private fun NothingDrawnPreview() = LopaTheme {
  DrawScreen(RoutePlan(loop = true), ActivityType.RUN, 390, rememberMapAt(null, previewStops[0]))
}
