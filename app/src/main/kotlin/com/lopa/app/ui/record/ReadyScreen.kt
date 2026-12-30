package com.lopa.app.ui.record

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.permission.Missing
import com.lopa.app.permission.canStart
import com.lopa.app.record.GpsPoint
import com.lopa.app.record.MAX_ACCURACY_M
import com.lopa.app.ui.map.LiveMap
import com.lopa.app.ui.map.LiveMapState
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.parts.ActivitySwitch
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.GlassSource
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.parts.Toggle
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.glass
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color

@Composable
internal fun ReadyScreen(
  activity: ActivityType,
  missing: List<Missing>,
  position: GpsPoint?,
  start: GpsPoint?,
  voice: Boolean,
  autoPause: Boolean,
  onPick: (ActivityType) -> Unit = {},
  onVoice: (Boolean) -> Unit = {},
  onAutoPause: (Boolean) -> Unit = {},
  onFix: (Missing) -> Unit = {},
  onStart: () -> Unit = {},
  onClose: () -> Unit = {},
) {
  val map = remember { LiveMapState() }
  val glass = rememberGlassSource()
  var cardHeight by remember { mutableIntStateOf(0) }
  val density = LocalDensity.current
  Box(Modifier.fillMaxSize()) {
    LiveMap(
      route = emptyList(),
      position = position,
      activity = activity,
      state = map,
      modifier = Modifier.fillMaxSize().behindGlass(glass),
      start = start,
      top = 96.dp,
      bottom = with(density) { cardHeight.toDp() },
    )
    Row(
      Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 4.dp),
      Arrangement.SpaceBetween,
      Alignment.CenterVertically,
    ) {
      RoundButton(R.drawable.ic_close, stringResource(R.string.close), onClose, glass = glass)
      GpsPill(position?.accuracyM, glass)
    }
    Column(
      Modifier.align(Alignment.BottomCenter).onSizeChanged { cardHeight = it.height },
      Arrangement.spacedBy(8.dp),
    ) {
      Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        Arrangement.SpaceBetween,
        Alignment.Bottom,
      ) {
        MapCredit()
        AnimatedVisibility(!map.following) {
          RoundButton(
            R.drawable.ic_gps,
            stringResource(R.string.back_to_me),
            map::follow,
            glass = glass,
          )
        }
      }
      Column(
        Modifier.navigationBarsPadding()
          .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
          .glass(glass, 36.dp)
          .padding(16.dp),
        Arrangement.spacedBy(4.dp),
      ) {
        ActivitySwitch(activity, onPick, Modifier.fillMaxWidth(), radius = 20.dp)
        missing.forEach { Need(it) { onFix(it) } }
        Option(R.drawable.ic_sound, stringResource(R.string.voice), voice, onVoice)
        Option(R.drawable.ic_pause, stringResource(R.string.auto_pause), autoPause, onAutoPause)
        val label = if (activity == ActivityType.RUN) R.string.start_run else R.string.start_walk
        if (Missing.GPS_OFF in missing) {
          BigButton(
            stringResource(R.string.turn_on_gps),
            { onFix(Missing.GPS_OFF) },
            Modifier.padding(top = 4.dp),
            Palette.amber,
            height = 72.dp,
          )
        } else {
          BigButton(
            stringResource(label),
            onStart,
            Modifier.padding(top = 4.dp),
            activity.color,
            enabled = canStart(missing),
            height = 72.dp,
          )
        }
      }
    }
  }
}

@Composable
private fun GpsPill(accuracyM: Float?, glass: GlassSource) {
  Row(
    Modifier.height(48.dp).glass(glass, 24.dp).padding(horizontal = 16.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(R.drawable.ic_gps, 20.dp, Palette.amber)
    Text(
      when {
        accuracyM == null -> stringResource(R.string.gps_searching)
        accuracyM > MAX_ACCURACY_M -> stringResource(R.string.gps_weak)
        else -> stringResource(R.string.gps_good, accuracyM.toInt())
      },
      color = Palette.text,
      style = MaterialTheme.typography.titleMedium,
    )
  }
}

@Composable
private fun Option(
  @DrawableRes icon: Int,
  title: String,
  on: Boolean,
  onChange: (Boolean) -> Unit,
) {
  Row(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .toggleable(on, role = Role.Switch, onValueChange = onChange)
      .heightIn(min = 52.dp)
      .padding(horizontal = 4.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(icon, 22.dp, Palette.amber)
    Text(
      title,
      Modifier.weight(1f),
      color = Palette.text,
      style = MaterialTheme.typography.titleMedium,
    )
    Toggle(on)
  }
}

/** Something that is not needed to start, but makes the recording better. */
@Composable
private fun Need(missing: Missing, onFix: () -> Unit) {
  val (icon, text, action) =
    when (missing) {
      Missing.FINE_LOCATION,
      Missing.GPS_OFF -> return
      Missing.STEPS -> Triple(R.drawable.ic_walk, R.string.need_steps, R.string.allow)
      Missing.NOTIFICATIONS -> Triple(R.drawable.ic_bell, R.string.need_notifications, R.string.allow)
      Missing.BATTERY -> Triple(R.drawable.ic_battery, R.string.need_battery, R.string.allow)
    }
  Row(
    Modifier.fillMaxWidth().padding(start = 4.dp).heightIn(min = 52.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(icon, 22.dp, Palette.amber)
    Text(
      stringResource(text),
      Modifier.weight(1f),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyMedium,
    )
    TextLink(stringResource(action), onFix, color = Palette.amber)
  }
}

@Preview(name = "siap", widthDp = 412, heightDp = 915)
@Composable
private fun ReadyPreview() = LopaTheme {
  ReadyScreen(ActivityType.RUN, emptyList(), previewPoint, null, voice = true, autoPause = true)
}

@Preview(name = "siap kurang", widthDp = 412, heightDp = 915)
@Composable
private fun NeedsPreview() = LopaTheme {
  ReadyScreen(
    ActivityType.WALK,
    listOf(Missing.GPS_OFF, Missing.STEPS, Missing.NOTIFICATIONS, Missing.BATTERY),
    null,
    null,
    voice = false,
    autoPause = true,
  )
}

internal val previewPoint = GpsPoint(0, 0, -6.2186, 106.8022, null, 4f, 3f)
