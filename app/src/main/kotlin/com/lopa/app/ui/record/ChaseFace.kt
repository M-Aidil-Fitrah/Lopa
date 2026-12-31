package com.lopa.app.ui.record

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Split
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.record.RunState
import com.lopa.app.training.Chase
import com.lopa.app.ui.kilo.MovingKilo
import com.lopa.app.ui.parts.FigureRow
import com.lopa.app.ui.parts.FigureText
import com.lopa.app.ui.parts.HugeFigure
import com.lopa.app.ui.parts.KilometreBar
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.training.YouPill
import kotlin.math.abs
import kotlin.math.exp

/** How far Kilo is ahead or behind, as big as the phone allows. */
@Composable
internal fun ChaseFace(
  run: RunState,
  chase: Chase,
  middle: @Composable () -> Unit,
  bottom: @Composable () -> Unit,
) {
  val gapM = chase.gapM(run.distanceM, run.movingMs)
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    TopRow(run, middle = middle)
    BoxWithConstraints(Modifier.weight(1f)) {
      val height = maxHeight
      val short = height < 440.dp
      Column(Modifier.padding(horizontal = 20.dp)) {
        Heading(
          stringResource(
            when {
              gapM > 0 -> R.string.kilo_ahead
              gapM < 0 -> R.string.kilo_behind
              else -> R.string.kilo_beside
            }
          ),
          stringResource(R.string.kilo_pace, formatPace(chase.paceSecPerKm)),
        )
        HugeFigure(
          stringResource(R.string.metres, abs(gapM)),
          Modifier.padding(top = Tall.gap)
            .height((height - NUMBERS_REST).coerceIn(80.dp, Tall.digits)),
        )
        ChaseTrack(run, chase, gapM)
        FigureRow(
          listOf(
            FigureText(
              stringResource(R.string.pace),
              formatPace(run.avgPaceSecPerKm),
              stringResource(R.string.per_km),
            ),
            FigureText(stringResource(R.string.time), formatDuration(run.movingMs)),
            FigureText(
              stringResource(R.string.forecast),
              chase.forecastMs(run.distanceM, run.movingMs)?.let { formatDuration(it) } ?: "--:--",
            ),
          ),
          Modifier.padding(top = if (short) 8.dp else 20.dp),
        )
        if (run.distanceFromSteps && !short) WeakSignal(Modifier.padding(top = 16.dp))
        val catchUp = chase.catchUpPace(run.distanceM, run.movingMs)
        LazyColumn(
          Modifier.padding(top = 16.dp)
            .weight(1f, fill = false)
            .clip(RoundedCornerShape(28.dp))
            .background(Palette.surface)
            .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
          items(run.splits.asReversed(), key = { it.km }) { split ->
            val passedMs = run.splits.take(split.km).sumOf { it.movingMs }
            ChaseRow(
              stringResource(R.string.km_number, split.km),
              formatPace(paceSecPerKm(1_000.0, split.movingMs)),
              distanceTo(chase.gapM(split.km * 1_000.0, passedMs)),
            )
          }
          if (catchUp != null) {
            item {
              ChaseRow(
                stringResource(if (gapM > 0) R.string.catch_up else R.string.hold_on),
                formatPace(catchUp),
                stringResource(R.string.catch_up_detail),
              )
            }
          }
        }
      }
    }
    bottom()
  }
}

@Composable
private fun distanceTo(gapM: Int): String =
  when {
    gapM > 0 -> stringResource(R.string.behind_kilo, gapM)
    gapM < 0 -> stringResource(R.string.before_kilo, -gapM)
    else -> stringResource(R.string.next_to_kilo)
  }

@Composable
private fun ChaseRow(label: String, pace: String, detail: String) {
  Row(
    Modifier.fillMaxWidth().height(46.dp).semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      label,
      Modifier.weight(.8f),
      color = Palette.textSecond,
      maxLines = 1,
      style = MaterialTheme.typography.bodyLarge,
    )
    Text(pace, Modifier.weight(1f), color = Palette.text, maxLines = 1, style = Numbers.small)
    Text(
      detail,
      Modifier.weight(2.2f),
      color = Palette.textSecond,
      maxLines = 1,
      textAlign = TextAlign.End,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/**
 * The whole way as a track. The runner is where they are, but a few metres to Kilo would not be
 * seen at this scale, so the space between the two is drawn larger.
 */
@Composable
private fun ChaseTrack(run: RunState, chase: Chase, gapM: Int) {
  val fill = (run.distanceM / chase.distanceM).toFloat().coerceIn(0f, 1f)
  val apart = if (gapM == 0) 0f else (52 + 90 * (1 - exp(-abs(gapM) / 60f))) * if (gapM > 0) 1 else -1
  val shown by animateFloatAsState(apart, tween(900))
  Column {
    BoxWithConstraints(Modifier.fillMaxWidth().height(KILO)) {
      val you = (maxWidth * fill - YOU / 2).coerceIn(0.dp, maxWidth - YOU)
      val kilo = (you + YOU / 2 + shown.dp - KILO / 2).coerceIn((-8).dp, maxWidth - KILO + 8.dp)
      MovingKilo(ActivityType.RUN, Modifier.offset(x = kilo, y = 2.dp).size(KILO))
      YouPill(Modifier.align(Alignment.BottomStart).offset(x = you, y = (-6).dp).width(YOU))
    }
    KilometreBar(fill, Palette.run)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
      Text(
        stringResource(R.string.kilometres, formatDistanceKm(run.distanceM)),
        color = Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        stringResource(R.string.km_left, formatDistanceKm(chase.distanceM - run.distanceM)),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyLarge,
      )
    }
  }
}

private val KILO = 96.dp
private val YOU = 56.dp

private val previewChase =
  previewRun.copy(
    distanceM = 2_310.0,
    movingMs = 697_000,
    avgPaceSecPerKm = 304,
    splits = listOf(Split(1, 301_000), Split(2, 302_000)),
    workout = Chase(300, 5_000),
  )

@Preview(name = "kejar kilo", widthDp = 412, heightDp = 915)
@Composable
private fun ChasePreview() = LopaTheme {
  RunningScreen(previewChase, emptyList(), previewPoint, true)
}

@Preview(name = "kejar kilo di depan", widthDp = 375, heightDp = 794)
@Composable
private fun LeadingPreview() = LopaTheme {
  RunningScreen(previewChase.copy(movingMs = 660_000), emptyList(), previewPoint, true)
}

@Preview(name = "kejar kilo selesai", widthDp = 412, heightDp = 915)
@Composable
private fun WonPreview() = LopaTheme {
  KilometreScreen(
    previewChase.copy(
      distanceM = 5_003.0,
      movingMs = 1_489_000,
      splits = List(5) { Split(it + 1, 297_600) },
    ),
    {},
    { Controls(true, {}, {}, {}) },
  )
}
