package com.lopa.app.record

/**
 * Puts the steps of the step sensor and of [StepMeter] together. The sensor is careful but holds
 * back the first five to ten steps; the meter answers at once. Whoever saw more steps is right,
 * though the meter may not run away from a sensor that is awake.
 */
class StepCounter {
  private var bySensor = 0
  private var byMeter = 0
  private var counted = 0
  private var mostAhead = 0
  private var lastMs = 0L
  private var sensorMs: Long? = null

  /** A step from the step sensor. Returns how many steps to add. */
  fun onSensor(elapsedMs: Long): Int {
    startAfreshAfterRest(elapsedMs)
    val wokeUp = !sensorIsAwake(elapsedMs)
    if (wokeUp) mostAhead = maxOf(byMeter - bySensor, 0) + MAY_LEAD
    sensorMs = elapsedMs
    bySensor++
    return countUpTo(bySensor)
  }

  /** A step seen in the accelerometer. Returns how many steps to add. */
  fun onMeter(elapsedMs: Long): Int {
    startAfreshAfterRest(elapsedMs)
    if (sensorIsAwake(elapsedMs) && byMeter - bySensor >= mostAhead) return 0
    byMeter++
    return countUpTo(byMeter)
  }

  private fun countUpTo(steps: Int): Int {
    val added = (steps - counted).coerceAtLeast(0)
    counted += added
    return added
  }

  private fun sensorIsAwake(nowMs: Long) = sensorMs.let { it != null && nowMs - it <= ASLEEP_MS }

  private fun startAfreshAfterRest(nowMs: Long) {
    if (nowMs - lastMs > REST_MS) {
      bySensor = 0
      byMeter = 0
      counted = 0
      sensorMs = null
    }
    lastMs = maxOf(lastMs, nowMs)
  }

  private companion object {
    const val MAY_LEAD = 5
    const val ASLEEP_MS = 5_000
    const val REST_MS = 10_000
  }
}
