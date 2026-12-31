package com.lopa.app.steps

import android.os.SystemClock
import com.lopa.app.settings.Settings
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull

/** Brings the counter of the phone into [days], and says when it is time to move. */
class DailySteps(
  val source: DayStepSource,
  val days: StepDays,
  private val settings: Settings,
  private val isRecording: () -> Boolean,
  private val remind: (steps: Int) -> Unit,
) {
  /** Reads the counter once, for when nobody is looking. */
  suspend fun count() {
    val reading = withTimeoutOrNull(WAIT_MS) { source.readings().firstOrNull() } ?: return
    add(reading, seen = false)
  }

  /** Keeps up with the counter for as long as someone is looking. */
  suspend fun follow() =
    source.readings().conflate().collect {
      add(it, seen = true)
      delay(PAUSE_MS)
    }

  private suspend fun add(reading: StepReading, seen: Boolean) {
    val bootedAtMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
    val steps = days.add(reading, bootedAtMs) + if (isRecording()) Sitting.ENOUGH else 0
    val before = settings.sitting
    val (after, itIsTime) = before.after(steps, reading.atMs, ZoneId.systemDefault())
    settings.sitting = after
    if (itIsTime && !seen && settings.moveReminder.on.value) remind(before.steps + steps)
  }

  private companion object {
    const val WAIT_MS = 5_000L
    const val PAUSE_MS = 1_000L
  }
}
