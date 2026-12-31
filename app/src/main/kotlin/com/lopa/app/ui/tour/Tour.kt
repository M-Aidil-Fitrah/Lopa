package com.lopa.app.ui.tour

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.MovingKilo
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.theme.Palette
import kotlin.math.roundToInt

/** Where the things are that the tour points at. */
class TourPlaces {
  internal val bounds = mutableStateMapOf<TourStop, Rect>()
}

/** Null when there is no tour to show. */
val LocalTourPlaces = staticCompositionLocalOf<TourPlaces?> { null }

/** Marks what the tour points at. */
fun Modifier.tourStop(stop: TourStop): Modifier = composed {
  val places = LocalTourPlaces.current ?: return@composed this
  onGloballyPositioned { places.bounds[stop] = it.boundsInRoot() }
}

/** A short walk over the home screen for someone who opens Lopa for the first time. */
@Composable
fun Tour(places: TourPlaces, first: TourStop = TourStop.ACTIVITY, onDone: () -> Unit) {
  var stop by rememberSaveable { mutableStateOf(first) }
  val target = places.bounds[stop] ?: return
  val moves = motionAllowed()
  BackHandler(onBack = onDone)
  val light by animateRectAsState(target, tween(if (moves) 420 else 0, easing = Arriving))
  // Taking all touches keeps the screen below still.
  Box(Modifier.fillMaxSize().pointerInput(Unit) {}.drawBehind { spotlight(light) }) {
    AnimatedContent(
      stop,
      transitionSpec = {
        (fadeIn(tween(240, 120)) + slideInVertically(tween(360, 120, Arriving)) { it / 40 })
          .togetherWith(fadeOut(tween(120)))
      },
    ) { shown ->
      Balloon(
        shown,
        places.bounds[shown] ?: target,
        onSkip = onDone,
        onNext = { shown.next()?.let { stop = it } ?: onDone() },
      )
    }
  }
}

private fun DrawScope.spotlight(target: Rect) {
  val around = target.inflate(6.dp.toPx())
  val radius = CornerRadius(minOf(around.height / 2, 40.dp.toPx()))
  val hole = RoundRect(around, radius)
  val dark =
    Path().apply {
      fillType = PathFillType.EvenOdd
      addRect(Rect(0f, 0f, size.width, size.height))
      addRoundRect(hole)
    }
  drawPath(dark, Palette.deep, alpha = .8f)
  drawPath(Path().apply { addRoundRect(hole) }, Palette.amber, style = Stroke(2.dp.toPx()))
}

@Composable
private fun Balloon(stop: TourStop, target: Rect, onSkip: () -> Unit, onNext: () -> Unit) {
  BoxWithConstraints(Modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val screen = constraints.maxHeight.toFloat()
    val side = with(density) { 20.dp.toPx() }
    val below = placeBalloon(target, 0f, 0f, screen).below
    Layout(
      content = {
        Card(stop, onSkip, onNext, Modifier.pointer(target.center.x - side, below))
        when (stop) {
          TourStop.ACTIVITY -> Kilo(KiloPose.STANDING, Modifier.size(KILO))
          TourStop.WEEK -> MovingKilo(ActivityType.WALK, Modifier.size(KILO))
          TourStop.RECORD -> MovingKilo(ActivityType.RUN, Modifier.size(KILO))
          TourStop.PROGRESS -> Kilo(KiloPose.CHEERING, Modifier.size(KILO))
          TourStop.MAP -> MovingKilo(ActivityType.RUN, Modifier.size(KILO))
        }
      }
    ) { (card, kilo), limits ->
      val width = (limits.maxWidth - 2 * side).roundToInt()
      val balloon = card.measure(Constraints.fixedWidth(width))
      val standing = kilo.measure(Constraints())
      val hooves = standing.height * HOOVES
      val place = placeBalloon(target, balloon.height.toFloat(), hooves, screen)
      layout(limits.maxWidth, limits.maxHeight) {
        balloon.place(side.roundToInt(), place.top.roundToInt())
        standing.place((side + 20.dp.toPx()).roundToInt(), (place.top - hooves).roundToInt())
      }
    }
  }
}

private val KILO = 116.dp

/** How far down in its square Kilo touches the ground. */
private const val HOOVES = 233f / 240

/** The tip of the balloon, at [x], on the side of what it is about. */
private fun Modifier.pointer(x: Float, below: Boolean) = drawBehind {
  val half = 14.dp.toPx()
  val high = 12.dp.toPx()
  val middle = x.coerceIn(28.dp.toPx() + half, size.width - 28.dp.toPx() - half)
  val edge = if (below) 1f else size.height - 1
  val tip = if (below) -high else size.height + high
  val soft = 3.dp.toPx()
  val path =
    Path().apply {
      moveTo(middle - half, edge)
      lineTo(middle - soft, tip + if (below) soft else -soft)
      quadraticTo(middle, tip, middle + soft, tip + if (below) soft else -soft)
      lineTo(middle + half, edge)
      close()
    }
  drawPath(path, Palette.cream)
}

@Composable
private fun Card(stop: TourStop, onSkip: () -> Unit, onNext: () -> Unit, modifier: Modifier) {
  val last = stop.next() == null
  Column(
    modifier.background(Palette.cream, RoundedCornerShape(28.dp)).padding(20.dp),
    Arrangement.spacedBy(4.dp),
  ) {
    Text(
      stringResource(stop.title),
      color = Palette.onBright,
      style = MaterialTheme.typography.titleLarge,
    )
    Text(
      stringResource(stop.text),
      color = Palette.onBright,
      style = MaterialTheme.typography.bodyLarge,
    )
    Row(
      Modifier.padding(top = 12.dp),
      Arrangement.spacedBy(8.dp),
      Alignment.CenterVertically,
    ) {
      Dots(stop, Modifier.weight(1f))
      if (!last) Choice(stringResource(R.string.tour_skip), Color.Transparent, onSkip)
      Choice(stringResource(if (last) R.string.tour_done else R.string.tour_next), Palette.run, onNext)
    }
  }
}

@Composable
private fun Dots(stop: TourStop, modifier: Modifier) {
  val label = stringResource(R.string.tour_step, stop.ordinal + 1, TourStop.entries.size)
  Row(
    modifier.clearAndSetSemantics { contentDescription = label },
    Arrangement.spacedBy(6.dp),
  ) {
    TourStop.entries.forEach {
      val here = it == stop
      Spacer(
        Modifier.size(if (here) 24.dp else 8.dp, 8.dp)
          .background(Palette.onBright.copy(alpha = if (here) 1f else .24f), CircleShape)
      )
    }
  }
}

@Composable
private fun Choice(text: String, color: Color, onClick: () -> Unit) {
  val shape = RoundedCornerShape(18.dp)
  Box(
    Modifier.background(color, shape)
      .pressable(onClick = onClick, shape = shape)
      .heightIn(min = 48.dp)
      .padding(horizontal = 20.dp),
    Alignment.Center,
  ) {
    Text(text, color = Palette.onBright, style = MaterialTheme.typography.titleMedium)
  }
}
