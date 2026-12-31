package com.lopa.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.format.formatDuration
import com.lopa.app.progress.GoalProgress
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.progress.Estimate
import com.lopa.app.ui.progress.nameOf
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlin.math.roundToInt

/** What changed lately for a runner: a new record, the time to expect in a race, and the goal. */
@Composable
internal fun ProgressCards(
  record: Effort?,
  estimateMs: Long?,
  goal: GoalProgress?,
  onOpen: (String) -> Unit,
  onGoal: (RaceDistance?) -> Unit,
) {
  if (record == null && estimateMs == null && goal == null) return
  Column(
    Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp),
    Arrangement.spacedBy(12.dp),
  ) {
    if (record != null || estimateMs != null) {
      Row(Modifier.fillMaxWidth().height(140.dp), Arrangement.spacedBy(12.dp)) {
        if (record != null) NewRecord(record, Modifier.weight(228f)) { onOpen(record.recordingId) }
        if (estimateMs != null) {
          Estimate(
            RaceDistance.TEN_KM,
            estimateMs,
            Modifier.weight(132f).fillMaxHeight(),
            side = 16.dp,
          )
        }
      }
    }
    if (goal != null) Goal(goal) { onGoal(goal.goal.distance) }
  }
}

@Composable
private fun NewRecord(record: Effort, modifier: Modifier, onOpen: () -> Unit) {
  Box(
    modifier
      .fillMaxHeight()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.run)
      .clickable(role = Role.Button, onClick = onOpen)
  ) {
    Kilo(
      KiloPose.CHEERING,
      Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = 2.dp).size(86.dp),
    )
    Column(
      Modifier.fillMaxHeight().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
      Arrangement.SpaceBetween,
    ) {
      Text(
        stringResource(R.string.new_record_short, nameOf(record.distance)),
        color = Palette.onBright,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        formatDuration(record.movingMs),
        color = Palette.onBright,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(Numbers.medium.fontSize, Numbers.large.fontSize),
        style = Numbers.large,
      )
    }
  }
}

@Composable
private fun Goal(progress: GoalProgress, onOpen: () -> Unit) {
  val left = progress.leftMs
  val record = progress.record
  Row(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.surface)
      .clickable(role = Role.Button, onClick = onOpen)
      .heightIn(min = 136.dp)
      .padding(horizontal = 24.dp, vertical = 20.dp),
    Arrangement.spacedBy(20.dp),
    Alignment.CenterVertically,
  ) {
    Ring(progress.share.coerceIn(0f, 1f))
    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
      Text(
        nameOf(progress.goal),
        color = Palette.text,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        when {
          left == null || record == null ->
            stringResource(R.string.goal_never, nameOf(progress.goal.distance))
          progress.reached -> stringResource(R.string.goal_reached)
          else ->
            stringResource(
              R.string.goal_left_from_record,
              formatDuration(left),
              formatDuration(record.movingMs),
            )
        },
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

@Composable
private fun Ring(share: Float) {
  val at = remember { Animatable(0f) }
  val moves = motionAllowed()
  LaunchedEffect(share, moves) {
    if (moves) at.animateTo(share, tween(900, 200, Arriving)) else at.snapTo(share)
  }
  Box(
    Modifier.size(88.dp).drawBehind {
      val line = 14.dp.toPx()
      val inside = Size(size.width - line, size.height - line)
      val corner = Offset(line / 2, line / 2)
      drawArc(Palette.raised, 0f, 360f, false, corner, inside, style = Stroke(line))
      if (at.value > 0f) {
        val round = Stroke(line, cap = StrokeCap.Round)
        drawArc(Palette.run, -90f, 360 * at.value, false, corner, inside, style = round)
      }
    },
    Alignment.Center,
  ) {
    Text(
      "${(share * 100).roundToInt()}%",
      color = Palette.text,
      style = Numbers.small,
    )
  }
}
