package com.lopa.app.steps

import java.time.Instant
import java.time.ZoneId

/** Few [steps] since a while. */
data class Sitting(val sinceMs: Long, val steps: Int) {
  /** What it is after [newSteps], and whether it is time to get up. */
  fun after(newSteps: Int, nowMs: Long, zone: ZoneId): Pair<Sitting, Boolean> {
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    fun at(hour: Int) = now.toLocalDate().atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    // Nobody is told off for sleeping.
    val since = maxOf(sinceMs, at(FROM_HOUR))
    val enough = (if (since == sinceMs) steps else 0) + newSteps
    return when {
      nowMs < at(FROM_HOUR) || nowMs > at(TO_HOUR) || enough >= ENOUGH -> Sitting(nowMs, 0) to false
      nowMs - since >= AN_HOUR_MS -> Sitting(nowMs, 0) to true
      else -> Sitting(since, enough) to false
    }
  }

  companion object {
    const val FROM_HOUR = 8
    const val TO_HOUR = 20

    /** About two minutes of walking. */
    const val ENOUGH = 250
    private const val AN_HOUR_MS = 60 * 60_000L
  }
}
