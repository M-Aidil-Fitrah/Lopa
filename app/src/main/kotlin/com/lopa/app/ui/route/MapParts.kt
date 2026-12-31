package com.lopa.app.ui.route

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.permission.Missing
import com.lopa.app.permission.canStart
import com.lopa.app.record.LocationSource
import com.lopa.app.route.RoutePoint
import com.lopa.app.ui.map.DrawnMapState
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.GlassSource
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.TextBox
import com.lopa.app.ui.parts.glass
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.record.rememberFixer
import com.lopa.app.ui.record.rememberGpsPoint
import com.lopa.app.ui.record.rememberReadiness
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette

/** Shows where the phone is on [map]. Asks for what is missing first. */
@Composable
internal fun rememberGoToMe(map: DrawnMapState): () -> Unit {
  val app = LocalContext.current.applicationContext as LopaApp
  val readiness = rememberReadiness(app.location, app.steps)
  val fix = rememberFixer()
  var wanted by remember { mutableStateOf(false) }
  val point = rememberGpsPoint(app.location, enabled = wanted && canStart(readiness.missing))
  LaunchedEffect(point) {
    if (wanted && point != null) {
      map.goTo(RoutePoint(0, point.lat, point.lon))
      wanted = false
    }
  }
  return {
    val missing = readiness.missing
    when {
      Missing.FINE_LOCATION in missing -> fix(Missing.FINE_LOCATION)
      Missing.GPS_OFF in missing -> fix(Missing.GPS_OFF)
      else -> {
        app.location.lastKnown()?.let { map.goTo(RoutePoint(0, it.lat, it.lon)) }
        wanted = true
      }
    }
  }
}

/** A map that opens at [route], else around [me], else with all of Indonesia. */
@Composable
internal fun rememberMapAt(route: List<RoutePoint>?, me: RoutePoint?): DrawnMapState = remember {
  DrawnMapState().apply {
    when {
      !route.isNullOrEmpty() -> show(route, glide = false)
      me != null -> goTo(me, glide = false)
      else -> show(INDONESIA, glide = false)
    }
  }
}

private val INDONESIA = listOf(RoutePoint(0, 5.9, 95.0), RoutePoint(0, -11.0, 141.0))

internal fun LocationSource.lastPlace(): RoutePoint? =
  lastKnown()?.let { RoutePoint(0, it.lat, it.lon) }

/** The way out, the name of the screen, and one step back, all floating over the map. */
@Composable
internal fun MapTitle(title: String, glass: GlassSource, onClose: () -> Unit, onUndo: (() -> Unit)?) {
  Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
    RoundButton(R.drawable.ic_close, stringResource(R.string.close), onClose, glass = glass)
    Box(
      Modifier.align(Alignment.Center).height(48.dp).glass(glass, 24.dp).padding(horizontal = 20.dp),
      Alignment.Center,
    ) {
      Text(
        title,
        Modifier.semantics { heading() },
        color = Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
    }
    if (onUndo != null) {
      RoundButton(
        R.drawable.ic_undo,
        stringResource(R.string.undo_stop),
        onUndo,
        Modifier.align(Alignment.CenterEnd),
        glass = glass,
      )
    }
  }
}

/** The glass card at the bottom of a map. */
@Composable
internal fun MapPanel(glass: GlassSource, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  Column(
    modifier.padding(horizontal = 12.dp).fillMaxWidth().glass(glass, 36.dp).padding(16.dp),
    Arrangement.spacedBy(12.dp),
    content = content,
  )
}

/** Behind what can be tapped on glass, whatever is under it. */
internal val QuietOnGlass
  get() = Palette.text.copy(alpha = .1f)

/** One of two actions next to each other. */
@Composable
internal fun RowScope.PanelButton(
  text: String,
  onClick: () -> Unit,
  @DrawableRes icon: Int? = null,
  color: Color = QuietOnGlass,
  enabled: Boolean = true,
) {
  val tint =
    when {
      !enabled -> Palette.textFaint
      color == QuietOnGlass -> Palette.text
      else -> Palette.onBright
    }
  Row(
    Modifier.weight(1f)
      .pressable(enabled, onClick, RoundedCornerShape(24.dp))
      .background(if (enabled) color else QuietOnGlass)
      .heightIn(min = 64.dp)
      .padding(horizontal = 6.dp, vertical = 8.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
  ) {
    if (icon != null) LopaIcon(icon, 20.dp, tint)
    Text(
      text,
      color = tint,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.titleMedium,
    )
  }
}

/** The distance on the left, and a line or two about it on the right. */
@Composable
internal fun PanelFigure(value: String, unit: String, first: String, second: String?) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 6.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    Row(Modifier.semantics(mergeDescendants = true) {}) {
      Text(value, Modifier.alignByBaseline(), color = Palette.text, maxLines = 1, style = Numbers.large)
      Text(
        unit,
        Modifier.alignByBaseline().padding(start = 6.dp),
        color = Palette.textSecond,
        style = MaterialTheme.typography.titleLarge,
      )
    }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
      Text(
        first,
        color = Palette.text,
        textAlign = TextAlign.End,
        style = MaterialTheme.typography.titleMedium,
      )
      if (second != null) {
        Text(
          second,
          color = Palette.textSecond,
          textAlign = TextAlign.End,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

/** Asks what to call something. */
@Composable
internal fun AskName(
  title: String,
  start: String,
  usual: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var name by rememberSaveable { mutableStateOf(start) }
  Dialog(onDismiss) {
    Column(
      Modifier.background(Palette.ground, RoundedCornerShape(32.dp)).padding(20.dp),
      Arrangement.spacedBy(20.dp),
    ) {
      Text(title, color = Palette.text, style = MaterialTheme.typography.titleLarge)
      TextBox(name, { name = it.take(60) }, usual, title)
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BigButton(
          stringResource(R.string.cancel),
          onDismiss,
          Modifier.weight(1f),
          Palette.raised,
          height = 56.dp,
        )
        BigButton(
          stringResource(R.string.save),
          { onSave(name.trim().ifEmpty { usual }) },
          Modifier.weight(1f),
          height = 56.dp,
        )
      }
    }
  }
}

@Composable
internal fun usualRouteName(distanceM: Double): String =
  stringResource(R.string.usual_route_name, formatDistanceKm(distanceM))

/** Streets like those around a park, for the previews. */
internal val previewStops =
  listOf(
      -6.2235 to 106.8075,
      -6.2272 to 106.7995,
      -6.2215 to 106.7988,
      -6.2142 to 106.7998,
      -6.2140 to 106.8045,
    )
    .map { (lat, lon) -> RoutePoint(0, lat, lon) }
