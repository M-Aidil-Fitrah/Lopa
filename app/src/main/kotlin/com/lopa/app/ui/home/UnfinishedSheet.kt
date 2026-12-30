package com.lopa.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color

/** Asks what to do with a recording that stopped because the phone or the app was closed. */
@Composable
fun UnfinishedSheet(
  recording: RecordingEntity,
  onContinue: () -> Unit = {},
  onKeep: () -> Unit = {},
  onDiscard: () -> Unit = {},
) {
  var confirming by rememberSaveable { mutableStateOf(false) }
  val run = recording.activity == ActivityType.RUN
  val km = formatDistanceKm(recording.distanceM)
  val moves = motionAllowed()
  val shown = remember { Animatable(if (moves) 0f else 1f) }
  LaunchedEffect(Unit) { shown.animateTo(1f, tween(420, easing = Arriving)) }
  Box(
    Modifier.fillMaxSize()
      .drawBehind { drawRect(Palette.deep, alpha = .74f * shown.value) }
      .pointerInput(Unit) { detectTapGestures {} },
    Alignment.BottomCenter,
  ) {
    Column(Modifier.graphicsLayer { translationY = (1f - shown.value) * size.height }) {
      // He sits on the edge of the sheet, so his feet reach into it.
      Kilo(KiloPose.RESTING, Modifier.zIndex(1f).padding(start = 28.dp).size(168.dp).offset(y = 26.dp))
      Column(
        Modifier.fillMaxWidth()
          .background(Palette.surface, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
          .navigationBarsPadding()
          .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 12.dp),
        Arrangement.spacedBy(16.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            stringResource(if (run) R.string.unfinished_run else R.string.unfinished_walk),
            color = Palette.text,
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            stringResource(
              R.string.unfinished_detail,
              (recording.distanceM / 1000).toInt() + 1,
              km,
            ),
            color = Palette.textSecond,
            style = MaterialTheme.typography.bodyLarge,
          )
        }
        BigButton(
          stringResource(R.string.continue_recording),
          onContinue,
          color = recording.activity.color,
        )
        BigButton(stringResource(R.string.keep_recording), onKeep, color = Palette.raised)
        TextLink(stringResource(R.string.discard), { confirming = true }, Modifier.fillMaxWidth())
      }
    }
  }
  if (confirming) {
    Confirm(
      title = stringResource(R.string.discard_question, km),
      text = R.string.discard_warning,
      action = R.string.discard,
      onDismiss = { confirming = false },
      onConfirm = onDiscard,
    )
  }
}

@Preview(name = "belum disimpan", widthDp = 412, heightDp = 915)
@Composable
private fun UnfinishedPreview() = LopaTheme {
  Box(Modifier.fillMaxSize().background(Palette.ground)) {
    UnfinishedSheet(
      RecordingEntity("1", ActivityType.RUN, 0, distanceM = 4_630.0, movingMs = 0, updatedAtMs = 0)
    )
  }
}
