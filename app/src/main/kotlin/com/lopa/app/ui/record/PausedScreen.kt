package com.lopa.app.ui.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.format.formatDuration
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.HugeFigure
import com.lopa.app.ui.parts.glass
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color

/** Kilo rests on the track, and the big figure says for how long. */
@Composable
internal fun PausedScreen(
  run: RunState,
  locked: Boolean,
  onUnlock: () -> Unit,
  onResume: () -> Unit,
  onFinish: () -> Unit,
) {
  val title = if (run.status == RunStatus.AUTO_PAUSED) R.string.auto_paused else R.string.paused
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    TopRow(run, middle = { if (locked) LockedPill() })
    Column(Modifier.padding(horizontal = 20.dp)) {
      Heading(stringResource(title), stringResource(R.string.waiting_time))
      HugeFigure(
        formatDuration(run.stoppedMs),
        Modifier.padding(top = Tall.gap).height(Tall.digits),
        Palette.textFaint,
      )
    }
    Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().drawBehind { lanes() }) {
      Kilo(
        KiloPose.RESTING,
        Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(KILO),
      )
      Column(
        Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp),
        Arrangement.spacedBy(20.dp),
      ) {
        ThreeFigures(
          run,
          Modifier.glass(null, 28.dp).padding(horizontal = 20.dp, vertical = 14.dp),
        )
        if (!locked) {
          Row(
            Modifier.navigationBarsPadding().padding(bottom = 24.dp),
            Arrangement.spacedBy(12.dp),
          ) {
            BigButton(
              stringResource(R.string.finish),
              onFinish,
              Modifier.weight(1f).widthIn(min = 120.dp).glass(null, 24.dp),
              Color.Transparent,
              height = 72.dp,
            )
            BigButton(
              stringResource(R.string.resume),
              onResume,
              Modifier.weight(1f),
              run.activity.color,
              height = 72.dp,
            )
          }
        }
      }
    }
    if (locked) SlideToUnlock(onUnlock)
  }
}

private val KILO = 264.dp

/** The bend of a track, with its outer lane right under Kilo. */
private fun DrawScope.lanes() {
  val scale = size.width / 412.dp.toPx()
  val top = (8.dp + KILO * GROUND).toPx()
  val lane = 26.dp.toPx() * scale
  var radius = 392.dp.toPx() * scale
  val middle = Offset(size.width / 2, top + radius)
  var first = true
  while (radius > lane) {
    drawCircle(
      if (first) Palette.raised else Palette.surface,
      radius - lane / 2,
      middle,
      style = Stroke(lane),
    )
    radius -= lane + 13.dp.toPx() * scale
    first = false
  }
}

/** Where the ground is in the square of a pose. */
private const val GROUND = .905f
