package com.lopa.app.record

import com.lopa.app.data.Split
import com.lopa.app.format.paceSecPerKm

/** The kilometre being covered right now. */
data class CurrentKilometre(val km: Int = 1, val meters: Double = 0.0, val paceSecPerKm: Int? = null)

/** Turns running totals into one time per kilometre. */
class SplitTracker(done: List<Split> = emptyList()) {
  var splits: List<Split> = done
    private set

  private var finishedAtMs = done.sumOf { it.movingMs }
  /** Null when an older kilometre did not know its steps. */
  private var finishedSteps =
    if (done.any { it.steps == null }) null else done.sumOf { it.steps ?: 0 }
  private var lastDistanceM = finishedM()
  private var lastMovingMs = finishedAtMs

  /** [steps] is how many the whole recording has so far. */
  fun update(distanceM: Double, movingMs: Long, steps: Int? = null) {
    while (distanceM >= finishedM() + KILOMETRE_M) {
      val part = (finishedM() + KILOMETRE_M - lastDistanceM) / (distanceM - lastDistanceM)
      val crossedAtMs = lastMovingMs + (part * (movingMs - lastMovingMs)).toLong()
      splits = splits + Split(splits.size + 1, crossedAtMs - finishedAtMs, stepsSince(steps))
      finishedSteps = steps
      finishedAtMs = crossedAtMs
    }
    lastDistanceM = distanceM
    lastMovingMs = movingMs
  }

  fun current(distanceM: Double, movingMs: Long): CurrentKilometre {
    val meters = distanceM - finishedM()
    val ms = (movingMs - finishedAtMs).coerceAtLeast(0)
    return CurrentKilometre(splits.size + 1, meters, paceSecPerKm(meters, ms))
  }

  private fun stepsSince(steps: Int?) = finishedSteps?.let { steps?.minus(it) }

  private fun finishedM() = splits.size * KILOMETRE_M

  private companion object {
    const val KILOMETRE_M = 1000.0
  }
}
