package com.lopa.app.ui.route

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.lopa.app.route.FollowedRoute
import com.lopa.app.route.RegularRoute
import com.lopa.app.route.RoutePlan
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.SavedRoute
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.map.RouteShape
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.settings.Group
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.training.SetUp
import kotlinx.coroutines.launch

/** The ways that are taken again and again, and the ones that were drawn. */
@Composable
fun RoutesRoute(
  onRegular: (String) -> Unit,
  onOwn: (String) -> Unit,
  onDraw: () -> Unit,
  onBack: () -> Unit,
) {
  val app = LocalContext.current.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  val regular by app.tracks.regular.collectAsStateWithLifecycle(null)
  val own by app.routes.all.collectAsStateWithLifecycle(null)
  RoutesScreen(
    regular ?: return,
    own ?: return,
    onRegular,
    onOwn,
    { scope.launch { app.routes.delete(it) } },
    onDraw,
    onBack,
  )
}

@Composable
private fun RoutesScreen(
  regular: List<RegularRoute>,
  own: List<SavedRoute>,
  onRegular: (String) -> Unit = {},
  onOwn: (String) -> Unit = {},
  onDelete: (String) -> Unit = {},
  onDraw: () -> Unit = {},
  onBack: () -> Unit = {},
) {
  var deleting by remember { mutableStateOf<SavedRoute?>(null) }
  SetUp(
    stringResource(R.string.routes),
    stringResource(R.string.draw_route),
    onDraw,
    onBack,
  ) {
    if (regular.isEmpty() && own.isEmpty()) {
      Text(
        stringResource(R.string.no_routes),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyLarge,
      )
    }
    if (regular.isNotEmpty()) {
      Group(stringResource(R.string.regular_routes)) {
        regular.forEach { RouteRow(it.route, it.activity, nameOf(it), timesAndLength(it), { onRegular(it.id) }) }
      }
    }
    if (own.isNotEmpty()) {
      Group(stringResource(R.string.own_routes)) {
        own.forEach { saved ->
          val length = stringResource(R.string.kilometres, formatDistanceKm(saved.plan.distanceM))
          RouteRow(saved.plan.route, ActivityType.RUN, saved.name, length, { onOwn(saved.id) }) {
            RoundButton(
              R.drawable.ic_delete,
              stringResource(R.string.delete_question, saved.name),
              { deleting = saved },
              tint = Palette.textSecond,
            )
          }
        }
      }
    }
  }
  deleting?.let {
    Confirm(
      stringResource(R.string.delete_question, it.name),
      R.string.delete_route_warning,
      R.string.delete,
      { deleting = null },
      { onDelete(it.id) },
    )
  }
}

/** Picks what to follow in the next recording. */
@Composable
internal fun PickRoute(onDone: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val regular by app.tracks.regular.collectAsStateWithLifecycle(null)
  val own by app.routes.all.collectAsStateWithLifecycle(null)
  PickRouteScreen(
    regular ?: return,
    own ?: return,
    onPick = {
      app.settings.follow(it)
      onDone()
    },
    onDone,
  )
}

@Composable
private fun PickRouteScreen(
  regular: List<RegularRoute>,
  own: List<SavedRoute>,
  onPick: (FollowedRoute?) -> Unit = {},
  onBack: () -> Unit = {},
) {
  SetUp(
    stringResource(R.string.pick_route),
    stringResource(R.string.no_route),
    { onPick(null) },
    onBack,
    color = Palette.raised,
  ) {
    if (own.isNotEmpty()) {
      Group(stringResource(R.string.own_routes)) {
        own.forEach {
          val length = stringResource(R.string.kilometres, formatDistanceKm(it.plan.distanceM))
          RouteRow(
            it.plan.route,
            ActivityType.RUN,
            it.name,
            length,
            { onPick(FollowedRoute(it.name, it.plan.route)) },
          )
        }
      }
    }
    if (regular.isNotEmpty()) {
      Group(stringResource(R.string.regular_routes)) {
        regular.forEach {
          val name = nameOf(it)
          RouteRow(
            it.route,
            it.activity,
            name,
            timesAndLength(it),
            { onPick(FollowedRoute(name, it.route)) },
          )
        }
      }
    }
  }
}

@Composable
internal fun nameOf(route: RegularRoute): String = route.name ?: usualRouteName(route.distanceM)

@Composable
private fun timesAndLength(route: RegularRoute) =
  stringResource(R.string.times_and_length, route.tracks.size, formatDistanceKm(route.distanceM))

@Composable
private fun RouteRow(
  route: List<RoutePoint>,
  activity: ActivityType,
  name: String,
  detail: String,
  onOpen: () -> Unit,
  end: @Composable () -> Unit = { LopaIcon(R.drawable.ic_chevron, 20.dp, Palette.textSecond) },
) {
  Row(
    Modifier.fillMaxWidth()
      .clickable(role = Role.Button, onClick = onOpen)
      .heightIn(min = 80.dp)
      .padding(start = 12.dp, end = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    RouteShape(route, activity, 64.dp)
    Column(Modifier.weight(1f)) {
      Text(name, color = Palette.text, style = MaterialTheme.typography.titleMedium)
      Text(detail, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
    }
    end()
  }
}

@Preview(name = "daftar rute", widthDp = 412, heightDp = 915)
@Composable
private fun RoutesPreview() = LopaTheme { RoutesScreen(listOf(previewRegular), previewOwn) }

@Preview(name = "daftar rute kosong", widthDp = 375, heightDp = 834)
@Composable
private fun NoRoutesPreview() = LopaTheme { RoutesScreen(emptyList(), emptyList()) }

@Preview(name = "ikuti rute", widthDp = 412, heightDp = 915)
@Composable
private fun PickRoutePreview() = LopaTheme { PickRouteScreen(listOf(previewRegular), previewOwn) }

private val previewOwn =
  listOf(SavedRoute("a", "Keliling taman", RoutePlan(previewStops, onRoads = false, loop = true)))
