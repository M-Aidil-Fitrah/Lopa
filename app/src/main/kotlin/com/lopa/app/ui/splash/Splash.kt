package com.lopa.app.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.lopa.app.R
import com.lopa.app.ui.kilo.drawKilo
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.theme.DarkColors
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Plays the opening when [fresh], and fades it out over [content]. A tap ends it early. */
@Composable
fun WithOpening(fresh: Boolean, content: @Composable () -> Unit) {
  var over by rememberSaveable { mutableStateOf(!fresh) }
  // The app is built behind the last, still picture, so that building it cannot stutter the opening.
  var ready by rememberSaveable { mutableStateOf(!fresh) }
  Box(Modifier.fillMaxSize()) {
    if (ready) content()
    if (!over) Splash(onPlayed = { ready = true }, onGone = { over = true })
  }
}

@Composable
private fun Splash(onPlayed: () -> Unit, onGone: () -> Unit) {
  val moves = motionAllowed()
  var time by remember { mutableFloatStateOf(if (moves) 0f else OPENING_S) }
  var skipped by remember { mutableStateOf(false) }
  val alpha = remember { Animatable(1f) }
  LaunchedEffect(Unit) {
    var last = withFrameNanos { it }
    while (time < OPENING_S && !skipped) {
      withFrameNanos { now ->
        // A phone that is still busy starting slows the opening down instead of jumping ahead.
        time = (time + ((now - last) / 1e9f).coerceAtMost(LONGEST_FRAME_S)).coerceAtMost(OPENING_S)
        last = now
      }
    }
    if (!moves) delay(STILL_MS)
    onPlayed()
    repeat(2) { withFrameNanos {} }
    alpha.animateTo(0f, tween(FADE_MS))
    onGone()
  }
  Opening(
    { time },
    Modifier.graphicsLayer { this.alpha = alpha.value }
      .clickable(
        interactionSource = null,
        indication = null,
        onClickLabel = stringResource(R.string.skip_opening),
      ) {
        skipped = true
      },
  )
}

private const val LONGEST_FRAME_S = 1 / 30f
private const val STILL_MS = 700L
private const val FADE_MS = 260

@Composable
private fun Opening(time: () -> Float, modifier: Modifier = Modifier) {
  val kilo = remember { OpeningKilo() }
  Spacer(
    modifier.fillMaxSize().drawBehind {
      val t = time()
      kilo.moveTo(t)
      drawOpening(t, kilo)
    }
  )
}

private fun DrawScope.drawOpening(t: Float, kilo: OpeningKilo) {
  drawRect(if (t < NIGHT_S) Palette.walk else Palette.ground)
  val scale = size.width / SCREEN_WIDTH
  val extra = ((size.height / scale - SCREEN_HEIGHT) / 2).coerceAtLeast(0f)
  scale(scale, Offset.Zero) {
    translate(0f, (size.height / scale - SCREEN_HEIGHT) / 2) {
      if (t < NIGHT_S) streaks(t)
      (0..3).forEach { letter(it, lane(it, t, extra)) }
      drawRect(
        Palette.ground,
        Offset(0f, LETTER_BOTTOM + floorDrop(t, extra)),
        Size(SCREEN_WIDTH, SCREEN_HEIGHT + extra),
      )
      beats.forEachIndexed { i, beat -> spray(i, (t - beat) / .26f) }
      translate(kilo.x, kilo.y) {
        scale(kilo.wide, kilo.tall, Offset.Zero) { drawKilo(kilo.angles, kilo.blink) }
      }
    }
  }
}

/** The ground that rushes by. */
private fun DrawScope.streaks(t: Float) {
  repeat(4) {
    val x = it * 190 - t * 330 - (t - .9f).coerceAtLeast(0f) * 500
    drawRoundRect(STREAK, Offset(x.mod(760f) - 180, 752f), Size(110f, 10f), CornerRadius(5f))
  }
}

private val STREAK = Color(0xFF5FA9CF)

private fun DrawScope.letter(index: Int, lane: Lane) {
  val middle = FIRST_LETTER + LETTER_WIDTH / 2 + index * LETTER_STEP + lane.x
  val shape = letterShape(index, lane.cut)
  translate(middle, LETTER_TOP + lane.y) {
    scale(lane.wide, 1f, Offset.Zero) {
      translate(-LETTER_WIDTH / 2, 0f) {
        val cream = CREAM_HEIGHT * lane.cream
        if (lane.cream < 1) clipRect(top = cream, bottom = LANE_HEIGHT, right = LETTER_WIDTH) {
          drawPath(shape, LANES[index])
        }
        if (lane.cream > 0) clipRect(top = 0f, bottom = cream, right = LETTER_WIDTH) {
          drawPath(shape, Palette.strong)
        }
      }
    }
  }
}

private const val LANE_HEIGHT = 1_500f
private const val CREAM_HEIGHT = 260f
private val LANES = listOf(Palette.run, DarkColors.amber, Color(0xFF2F86B5), DarkColors.red)

private val whole = lazyPaths(0f)
private val finished = lazyPaths(1f)

private fun lazyPaths(cut: Float) = List(4) { lazy { cutLetter(it, cut) } }

private fun letterShape(index: Int, cut: Float): Path =
  when (cut) {
    0f -> whole[index].value
    1f -> finished[index].value
    else -> cutLetter(index, cut)
  }

/** A lane with the insides of its letter opened up by [cut]. */
private fun cutLetter(index: Int, cut: Float): Path {
  val lane = Path().apply { addRect(Rect(0f, 0f, LETTER_WIDTH, LANE_HEIGHT)) }
  if (cut == 0f) return lane
  val holes = Path()
  fun hole(x: Float, y: Float, wide: Float, tall: Float, top: Float, bottom: Float) {
    val open = tall * cut
    val rect = Rect(Offset(x, y + (tall - open) / 2), Size(wide, open))
    val above = CornerRadius(top)
    val below = CornerRadius(bottom)
    holes.addRoundRect(RoundRect(rect, above, above, below, below))
  }
  fun rightHole(y: Float, tall: Float, radius: Float) {
    val open = tall * cut
    val rect = Rect(Offset(28f, y + (tall - open) / 2), Size(31f, open))
    val round = CornerRadius(radius)
    val sharp = CornerRadius(0f)
    holes.addRoundRect(RoundRect(rect, sharp, round, round, sharp))
  }
  fun fromRight(y: Float, tall: Float) {
    holes.addRect(Rect(Offset(28 + (1 - cut) * 61, y), Size(61 * cut, tall)))
  }
  fun corner(right: Boolean, y: Float, down: Boolean) {
    val x = if (right) LETTER_WIDTH else 0f
    val inwards = if (right) -CORNER * cut else CORNER * cut
    val along = if (down) CORNER * cut else -CORNER * cut
    val piece =
      Path().apply {
        moveTo(x + inwards, y)
        lineTo(x, y)
        lineTo(x, y + along)
        quadraticTo(x, y, x + inwards, y)
        close()
      }
    holes.op(holes, piece, PathOperation.Union)
  }
  when (index) {
    0 -> fromRight(-2f, 186f)
    1 -> {
      hole(28f, 26f, 31f, 158f, 9f, 9f)
      // The other letters go on below the floor, but the round foot of this one shows when it springs.
      holes.addRect(Rect(0f, LETTER_HEIGHT, LETTER_WIDTH, LANE_HEIGHT))
      corner(right = true, y = 0f, down = true)
      corner(right = false, y = 0f, down = true)
      corner(right = true, y = LETTER_HEIGHT, down = false)
      corner(right = false, y = LETTER_HEIGHT, down = false)
    }
    2 -> {
      rightHole(26f, 74f, 9f)
      fromRight(126f, 88f)
      corner(right = true, y = 0f, down = true)
      corner(right = true, y = 126f, down = false)
    }
    3 -> {
      hole(28f, 26f, 31f, 68f, 8f, 0f)
      hole(28f, 120f, 31f, 94f, 0f, 0f)
      corner(right = true, y = 0f, down = true)
      corner(right = false, y = 0f, down = true)
    }
  }
  return Path().apply { op(lane, holes, PathOperation.Difference) }
}

private const val CORNER = 24f
private const val LETTER_HEIGHT = LETTER_BOTTOM - LETTER_TOP

/** Dirt that flies up from under a hoof. [age] goes from 0 to 1. */
private fun DrawScope.spray(beat: Int, age: Float) {
  if (age !in 0f..1f) return
  val size = floatArrayOf(1.7f, 1.25f, 1f, 1f, 1f)[beat]
  val at = beats[beat]
  val middle = Offset(kiloX(at) + 46 * kiloScale(at), if (beat == 0) 706f else 664f)
  val start = (16 + 52 * age * age) * size
  val end = (16 + 52 * (1 - (1 - age).pow(3))) * size
  if (end - start < 1) return
  for (degrees in intArrayOf(-20, -52, -88)) {
    val angle = degrees * PI.toFloat() / 180
    val way = Offset(cos(angle), sin(angle))
    drawLine(
      if (beat % 2 == 0) Palette.cream else Palette.ground,
      middle + way * start,
      middle + way * end,
      7 * size,
      StrokeCap.Round,
    )
  }
}

@Preview(name = "mulai", widthDp = 206, heightDp = 458)
@Composable
private fun StartPreview() = LopaTheme { Opening({ .5f }) }

@Preview(name = "derap", widthDp = 206, heightDp = 458)
@Composable
private fun GallopPreview() = LopaTheme { Opening({ 1.2f }) }

@Preview(name = "lompat", widthDp = 206, heightDp = 458)
@Composable
private fun LeapPreview() = LopaTheme { Opening({ 1.95f }) }

@Preview(name = "potong", widthDp = 206, heightDp = 458)
@Composable
private fun CutPreview() = LopaTheme { Opening({ 2.15f }) }

@Preview(name = "huruf", widthDp = 206, heightDp = 458)
@Composable
private fun LettersPreview() = LopaTheme { Opening({ 2.6f }) }

@Preview(name = "akhir", widthDp = 412, heightDp = 915)
@Composable
private fun EndPreview() = LopaTheme { Opening({ OPENING_S }) }

@Preview(name = "akhir tinggi", widthDp = 206, heightDp = 520)
@Composable
private fun TallEndPreview() = LopaTheme { Opening({ 1.2f }) }

@Preview(name = "akhir pendek", widthDp = 206, heightDp = 366)
@Composable
private fun ShortEndPreview() = LopaTheme { Opening({ OPENING_S }) }
