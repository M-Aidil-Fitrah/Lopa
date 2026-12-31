package com.lopa.app.record

import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Finds steps in raw accelerometer readings: every landing pushes the phone up and lets it drop
 * again. A few even pushes in a row are needed before they count, so picking up the phone does not.
 */
class StepMeter {
  private var lastMs = 0L
  private var level = 0.0
  private var first = 0.0
  private var smooth = 0.0
  private var armed = false
  private val held = mutableListOf<Long>()
  private var lastStepMs = 0L
  private var walking = false

  /** Returns when the steps were taken that this reading makes sure of. */
  fun add(elapsedMs: Long, x: Float, y: Float, z: Float): List<Long> {
    val force = sqrt((x * x + y * y + z * z).toDouble())
    val sinceMs = elapsedMs - lastMs
    if (lastMs == 0L || sinceMs > SILENT_MS) startOver(force)
    lastMs = elapsedMs

    level += (force - level) * share(sinceMs, LEVEL_MS)
    first += (force - first) * share(sinceMs, SMOOTH_MS)
    smooth += (first - smooth) * share(sinceMs, SMOOTH_MS)
    val push = smooth - level
    if (push < -PUSH_MPS2 / 2) armed = true
    if (push < PUSH_MPS2 || !armed) return emptyList()
    if (elapsedMs - lastStepMs < SHORTEST_MS) return emptyList()
    armed = false
    return stepAt(elapsedMs)
  }

  private fun stepAt(ms: Long): List<Long> {
    if (ms - lastStepMs > LONGEST_MS) {
      walking = false
      held.clear()
    }
    lastStepMs = ms
    if (walking) return listOf(ms)

    held += ms
    while (!isEven()) held.removeAt(0)
    if (held.size < STEPS_NEEDED) return emptyList()
    walking = true
    return held.toList().also { held.clear() }
  }

  private fun isEven(): Boolean {
    val pauses = held.zipWithNext { a, b -> b - a }
    return pauses.size < 2 || pauses.max() <= pauses.min() * MOST_UNEVEN
  }

  private fun startOver(force: Double) {
    level = force
    first = force
    smooth = force
    armed = true
    walking = false
    held.clear()
  }

  /** How much of a new reading to take over, so that the pace of the readings does not matter. */
  private fun share(sinceMs: Long, overMs: Double) = 1 - exp(-sinceMs / overMs)

  private companion object {
    const val SILENT_MS = 1_000
    const val LEVEL_MS = 1_000.0
    const val SMOOTH_MS = 50.0
    const val PUSH_MPS2 = 0.4
    const val SHORTEST_MS = 250
    const val LONGEST_MS = 1_500
    const val STEPS_NEEDED = 4
    const val MOST_UNEVEN = 1.8
  }
}
