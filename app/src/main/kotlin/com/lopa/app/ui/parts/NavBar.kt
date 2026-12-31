package com.lopa.app.ui.parts

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import com.lopa.app.ui.tour.TourStop
import com.lopa.app.ui.tour.tourStop

enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
  HOME(R.string.home, R.drawable.ic_home),
  HISTORY(R.string.history, R.drawable.ic_history),
  PROGRESS(R.string.progress, R.drawable.ic_progress),
  MAP(R.string.map, R.drawable.ic_map),
}

/** How much a list needs at its end to scroll clear of the bar. */
val NAV_BAR_SPACE = 108.dp

/** Floats still over the content. The bright spot slides to the open tab. */
@Composable
fun NavBar(
  open: Tab,
  activity: ActivityType,
  glass: GlassSource?,
  onOpen: (Tab) -> Unit,
  onRecord: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    BoxWithConstraints(Modifier.weight(1f).height(68.dp).glass(glass, 34.dp).padding(6.dp)) {
      val width = maxWidth / Tab.entries.size
      Drop(open.ordinal, width, glass)
      Row(Modifier.fillMaxSize()) {
        Tab.entries.forEach { tab ->
          val tint by animateColorAsState(if (tab == open) Palette.accentText else Palette.text)
          Column(
            Modifier.weight(1f)
              .fillMaxHeight()
              .then(
                when (tab) {
                  Tab.PROGRESS -> Modifier.tourStop(TourStop.PROGRESS)
                  Tab.MAP -> Modifier.tourStop(TourStop.MAP)
                  else -> Modifier
                }
              )
              .clip(RoundedCornerShape(28.dp))
              .selectable(tab == open, role = Role.Tab) { onOpen(tab) },
            Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
          ) {
            LopaIcon(tab.icon, tint = tint)
            Text(
              stringResource(tab.label),
              color = tint,
              maxLines = 1,
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }
    }
    RecordButton(activity, onRecord)
  }
}

/** A drop of clearer glass on the open tab. The side it moves to goes first, so it stretches. */
@Composable
private fun Drop(at: Int, width: Dp, glass: GlassSource?) {
  val before = remember { intArrayOf(at) }
  val forward = remember(at) { (at >= before[0]).also { before[0] = at } }
  val first = spring<Dp>(dampingRatio = .8f, stiffness = 520f)
  val second = spring<Dp>(dampingRatio = .74f, stiffness = 210f)
  val start by animateDpAsState(width * at, if (forward) second else first)
  val end by animateDpAsState(width * (at + 1), if (forward) first else second)
  Box(
    Modifier.offset(x = start)
      .width((end - start).coerceAtLeast(width / 2))
      .fillMaxHeight()
      .glass(glass, 28.dp, lifted = false, bright = true)
  )
}

@Composable
private fun RecordButton(activity: ActivityType, onClick: () -> Unit) {
  val color by animateColorAsState(activity.color)
  val shade = Color.Black.copy(alpha = if (Palette.isLight) .35f else 1f)
  val description =
    if (activity == ActivityType.RUN) R.string.record_run else R.string.record_walk
  Box(
    Modifier.size(68.dp)
      .tourStop(TourStop.RECORD)
      .shadow(12.dp, CircleShape, ambientColor = shade, spotColor = shade)
      .background(color, CircleShape)
      .pressable(onClick = onClick, shape = CircleShape),
    Alignment.Center,
  ) {
    Icon(
      painterResource(activity.icon),
      stringResource(description),
      Modifier.size(32.dp),
      Palette.onBright,
    )
  }
}
