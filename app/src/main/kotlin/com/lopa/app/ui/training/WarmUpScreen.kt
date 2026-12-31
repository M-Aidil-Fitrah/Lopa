package com.lopa.app.ui.training

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.close
import com.lopa.app.format.formatDuration
import com.lopa.app.training.Buzz
import com.lopa.app.training.Buzzer
import com.lopa.app.training.WarmUpMove
import com.lopa.app.training.WarmUpNow
import com.lopa.app.training.warmUpAt
import com.lopa.app.ui.kilo.WarmingKilo
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.steady
import com.lopa.app.voice.Speaker

/** Six moves before a run. Kilo shows each of them, and the voice says what comes. */
@Composable
fun WarmUpRoute(voice: Boolean, onDone: () -> Unit) {
  var ms by rememberSaveable { mutableLongStateOf(0L) }
  val now = warmUpAt(ms)
  val done by rememberUpdatedState(onDone)
  LaunchedEffect(Unit) {
    var last = withFrameMillis { it }
    while (warmUpAt(ms) != null) {
      // Out of sight there are no frames, so the clock waits.
      val frame = withFrameMillis { it }
      ms += (frame - last).coerceAtMost(LONGEST_FRAME_MS)
      last = frame
    }
    done()
  }
  val context = LocalContext.current
  val speaker = remember { if (voice) Speaker(context) else null }
  val buzzer = remember { Buzzer(context) }
  DisposableEffect(speaker) { onDispose { speaker?.close() } }
  if (now != null) {
    val sentence = "${stringResource(now.move.title)}. ${stringResource(now.move.how)}."
    LaunchedEffect(now.index) {
      if (now.index > 0) buzzer.buzz(Buzz.SOON)
      speaker?.say(sentence)
    }
    WarmUpScreen(now, onSkip = onDone, onNext = { ms = now.nextAtMs })
  }
}

private const val LONGEST_FRAME_MS = 200L

@Composable
private fun WarmUpScreen(now: WarmUpNow, onSkip: () -> Unit = {}, onNext: () -> Unit = {}) {
  BackHandler(onBack = onSkip)
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding()) {
    ScreenTitle(
      R.drawable.ic_close,
      stringResource(R.string.close),
      stringResource(R.string.warm_up),
      onSkip,
    )
    Column(
      Modifier.weight(1f).padding(horizontal = 20.dp),
      Arrangement.Center,
      Alignment.CenterHorizontally,
    ) {
      Box(
        Modifier.weight(1f, fill = false)
          .sizeIn(maxWidth = 320.dp, maxHeight = 320.dp)
          .aspectRatio(1f)
          .drawBehind { ring(now.share) },
        Alignment.Center,
      ) {
        AnimatedContent(
          now.move,
          transitionSpec = { fadeIn(tween(220, 80)) togetherWith fadeOut(tween(120)) },
        ) {
          WarmingKilo(it, Modifier.fillMaxSize(.75f))
        }
      }
      Text(
        formatDuration((now.leftMs + 999) / 1_000 * 1_000),
        Modifier.padding(top = 16.dp),
        color = Palette.text,
        style = Numbers.large.steady(),
      )
      Text(
        stringResource(now.move.title),
        color = Palette.text,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.headlineMedium,
      )
      Text(
        stringResource(now.move.how),
        Modifier.widthIn(max = 320.dp).padding(top = 4.dp),
        color = Palette.textSecond,
        textAlign = TextAlign.Center,
        minLines = 2,
        style = MaterialTheme.typography.bodyLarge,
      )
      Row(Modifier.fillMaxWidth().padding(top = 28.dp), Arrangement.spacedBy(6.dp)) {
        WarmUpMove.entries.forEachIndexed { index, _ ->
          val color by animateColorAsState(if (index <= now.index) Palette.run else Palette.surface)
          Spacer(Modifier.weight(1f).height(8.dp).background(color, CircleShape))
        }
      }
      Text(
        stringResource(R.string.move_of, now.index + 1, WarmUpMove.entries.size, now.minutesLeft),
        Modifier.padding(top = 12.dp),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    Row(
      Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
      Arrangement.spacedBy(12.dp),
    ) {
      BigButton(stringResource(R.string.skip_warm_up), onSkip, Modifier.weight(.64f), Palette.raised)
      BigButton(stringResource(R.string.next_move), onNext, Modifier.weight(1f))
    }
  }
}

private fun DrawScope.ring(share: Float) {
  val width = 20.dp.toPx()
  val inset = Offset(width / 2, width / 2)
  val side = Size(size.width - width, size.height - width)
  drawArc(Palette.surface, 0f, 360f, false, inset, side, style = Stroke(width))
  drawArc(Palette.run, -90f, 360f * share, false, inset, side, style = Stroke(width, cap = StrokeCap.Round))
}

@get:StringRes
private val WarmUpMove.title
  get() =
    when (this) {
      WarmUpMove.WALK_ON_THE_SPOT -> R.string.move_walk
      WarmUpMove.SWING_LEFT -> R.string.move_swing_left
      WarmUpMove.SWING_RIGHT -> R.string.move_swing_right
      WarmUpMove.SQUAT -> R.string.move_squat
      WarmUpMove.HIGH_KNEES -> R.string.move_knees
      WarmUpMove.LIGHT_JUMPS -> R.string.move_jumps
    }

@get:StringRes
private val WarmUpMove.how
  get() =
    when (this) {
      WarmUpMove.WALK_ON_THE_SPOT -> R.string.how_walk
      WarmUpMove.SWING_LEFT,
      WarmUpMove.SWING_RIGHT -> R.string.how_swing
      WarmUpMove.SQUAT -> R.string.how_squat
      WarmUpMove.HIGH_KNEES -> R.string.how_knees
      WarmUpMove.LIGHT_JUMPS -> R.string.how_jumps
    }

@Preview(name = "pemanasan", widthDp = 412, heightDp = 915)
@Composable
private fun WarmUpPreview() = LopaTheme { WarmUpScreen(warmUpAt(130_000)!!) }

@Preview(name = "pemanasan pendek", widthDp = 360, heightDp = 640)
@Composable
private fun ShortWarmUpPreview() = LopaTheme { WarmUpScreen(warmUpAt(180_000)!!) }

@Preview(name = "gerakan", widthDp = 720, heightDp = 480)
@Composable
private fun MovesPreview() = LopaTheme {
  Column(Modifier.background(Palette.ground)) {
    WarmUpMove.entries.chunked(3).forEach { row ->
      Row { row.forEach { WarmingKilo(it, Modifier.size(240.dp)) } }
    }
  }
}
