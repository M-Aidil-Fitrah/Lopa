package com.lopa.app.record

import kotlin.math.sqrt

/** How hard the phone shook during one second, in m/s². About 0 on a table, 1 or more when walking. */
data class Motion(val elapsedMs: Long, val strength: Double)

/** Sums up raw accelerometer readings into one [Motion] per second. */
class ShakeMeter {
  private var startMs = 0L
  private var lastMs = 0L
  private var count = 0
  private var sum = 0.0
  private var sumOfSquares = 0.0

  /** Returns the second that just ended, or null while it is still going on. */
  fun add(elapsedMs: Long, x: Float, y: Float, z: Float): Motion? {
    if (count > 0 && elapsedMs - lastMs > SECOND_MS) count = 0
    if (count == 0) {
      startMs = elapsedMs
      sum = 0.0
      sumOfSquares = 0.0
    }
    val square = (x * x + y * y + z * z).toDouble()
    count++
    sum += sqrt(square)
    sumOfSquares += square
    lastMs = elapsedMs
    if (elapsedMs - startMs < SECOND_MS) return null

    val mean = sum / count
    val strength = sqrt((sumOfSquares / count - mean * mean).coerceAtLeast(0.0))
    count = 0
    return Motion(elapsedMs, strength)
  }

  private companion object {
    const val SECOND_MS = 1_000
  }
}
