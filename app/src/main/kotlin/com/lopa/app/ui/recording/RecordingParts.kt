package com.lopa.app.ui.recording

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Feel
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.DayPart
import com.lopa.app.format.dayPart
import com.lopa.app.route.RoutePoint
import com.lopa.app.ui.parts.Labelled
import com.lopa.app.ui.parts.Pill
import com.lopa.app.ui.parts.TextBox
import java.time.ZoneId
import kotlinx.coroutines.flow.map

private const val LONGEST_NAME = 60

private class Loaded(val recording: RecordingEntity?)

/** Shows [content] once the recording is read, and calls [onGone] when it is deleted. */
@Composable
fun WithRecording(id: String, onGone: () -> Unit, content: @Composable (RecordingEntity) -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val loaded by
    remember(id) { app.store.recording(id).map(::Loaded) }.collectAsStateWithLifecycle(null)
  val recording = (loaded ?: return).recording
  if (recording == null) LaunchedEffect(id) { onGone() } else content(recording)
}

/** The name the runner chose, or one like "Lari pagi". */
@Composable
fun nameOf(recording: RecordingEntity): String =
  recording.name ?: usualName(recording.activity, recording.startedAtMs)

/** The same outside of a screen. */
fun Resources.nameOf(recording: RecordingEntity): String =
  recording.name
    ?: getString(
      R.string.usual_name,
      getString(labelOf(recording.activity)),
      getString(partOfDay(recording.startedAtMs)),
    )

@Composable
fun usualName(activity: ActivityType, startedAtMs: Long): String =
  stringResource(
    R.string.usual_name,
    stringResource(labelOf(activity)),
    stringResource(partOfDay(startedAtMs)),
  )

private fun partOfDay(startedAtMs: Long): Int =
  when (dayPart(startedAtMs, ZoneId.systemDefault())) {
    DayPart.MORNING -> R.string.morning
    DayPart.NOON -> R.string.noon
    DayPart.AFTERNOON -> R.string.afternoon
    DayPart.NIGHT -> R.string.night
  }

fun labelOf(activity: ActivityType): Int =
  if (activity == ActivityType.RUN) R.string.run else R.string.walk

fun labelOf(feel: Feel): Int =
  when (feel) {
    Feel.EASY -> R.string.feel_easy
    Feel.RIGHT -> R.string.feel_right
    Feel.HARD -> R.string.feel_hard
    Feel.VERY_HARD -> R.string.feel_very_hard
  }

@Composable
fun NameField(name: String, usual: String, onChange: (String) -> Unit) {
  val label = stringResource(R.string.name)
  Labelled(label) { TextBox(name, { onChange(it.take(LONGEST_NAME)) }, usual, label) }
}

/** Tapping the chosen feeling again clears it. */
@Composable
fun FeelPills(feel: Feel?, onChange: (Feel?) -> Unit) {
  Labelled(stringResource(R.string.feel)) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Feel.entries.forEach { option ->
        Pill(stringResource(labelOf(option)), option == feel) {
          onChange(option.takeIf { it != feel })
        }
      }
    }
  }
}

/** The way of a recording. Null while it is read. */
@Composable
fun rememberRoute(id: String): List<RoutePoint>? {
  val store = (LocalContext.current.applicationContext as LopaApp).store
  return produceState<List<RoutePoint>?>(null, id) { value = store.route(id) }.value
}
