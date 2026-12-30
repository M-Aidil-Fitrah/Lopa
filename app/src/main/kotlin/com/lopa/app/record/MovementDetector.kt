package com.lopa.app.record

/** Tells from GPS speed, steps and shaking whether the runner has stopped, and when they move again. */
class MovementDetector {
  private val gps = Streak()
  private val steps = Streak()
  private val shaking = Streak()
  private var lastSignMs = 0L
  private var gpsKnownUntilMs = 0L
  private var motionKnownUntilMs: Long? = null
  private var previous: GpsPoint? = null
  private var stepsWork = false
  private var settingOff = true

  /**
   * Forgets earlier signs. Call whenever the recording starts, stops or continues, and say whether
   * the runner is already [moving] then.
   */
  fun reset(nowMs: Long, moving: Boolean = false) {
    settingOff = !moving
    lastSignMs = nowMs
    gpsKnownUntilMs = nowMs
    gps.clear()
    steps.clear()
    shaking.clear()
  }

  fun onPoint(p: GpsPoint) {
    if (p.accuracyM > MAX_ACCURACY_M) return
    // Nobody knows what happened while GPS was away, so do not call it standing still.
    if (!bodyKnown(p.elapsedMs) && p.elapsedMs - gpsKnownUntilMs > FRESH_MS) {
      lastSignMs = p.elapsedMs
    }
    val speed = p.speedMps?.toDouble() ?: previous?.let { p.speedFrom(it) } ?: 0.0
    previous = p
    gpsKnownUntilMs = p.elapsedMs
    if (speed < MOVING_MPS) {
      gps.clear()
    } else {
      gps.add(p.elapsedMs)
      sawMovement(p.elapsedMs)
    }
  }

  fun onStep(elapsedMs: Long) {
    stepsWork = true
    steps.add(elapsedMs)
    sawMovement(elapsedMs)
  }

  /** One shaken second may be a touch of the screen, so it takes two in a row. */
  fun onMotion(motion: Motion) {
    motionKnownUntilMs = motion.elapsedMs
    if (motion.strength < SHAKING_MPS2) {
      shaking.clear()
    } else {
      shaking.add(motion.elapsedMs)
      if (shaking.sinceMs() != null) sawMovement(motion.elapsedMs)
    }
  }

  /** When the runner stopped, or null while they move or when it is impossible to tell. */
  fun stillSince(nowMs: Long): Long? {
    val known = bodyKnown(nowMs) || nowMs - gpsKnownUntilMs <= FRESH_MS
    val patienceMs = if (settingOff) SETTING_OFF_MS else STILL_AFTER_MS
    return lastSignMs.takeIf { known && nowMs - it > patienceMs }
  }

  /** When the runner started moving again, or null while there are not enough signs of it. */
  fun movingAgainSince(): Long? =
    listOfNotNull(gps.sinceMs(), steps.sinceMs(), shaking.sinceMs()).minOrNull()

  private fun bodyKnown(atMs: Long): Boolean =
    stepsWork || motionKnownUntilMs.let { it != null && atMs - it <= FRESH_MS }

  private fun sawMovement(atMs: Long) {
    settingOff = false
    lastSignMs = maxOf(lastSignMs, atMs)
  }

  /** Signs that follow each other closely. */
  private class Streak {
    private var count = 0
    private var firstMs = 0L
    private var lastMs = 0L

    fun add(ms: Long) {
      if (count == 0 || ms - lastMs > MAX_PAUSE_MS) {
        count = 0
        firstMs = ms
      }
      count++
      lastMs = ms
    }

    fun clear() {
      count = 0
    }

    fun sinceMs(): Long? = firstMs.takeIf { count >= SIGNS_NEEDED }
  }

  private companion object {
    const val MOVING_MPS = 0.7
    const val STILL_AFTER_MS = 5_000

    /** Step sensors stay silent for about the first ten steps, then report them all at once. */
    const val SETTING_OFF_MS = 15_000
    const val FRESH_MS = 3_000
    const val SHAKING_MPS2 = 0.5
    const val MAX_PAUSE_MS = 3_000
    const val SIGNS_NEEDED = 2
  }
}

private fun GpsPoint.speedFrom(earlier: GpsPoint): Double {
  val seconds = (elapsedMs - earlier.elapsedMs) / 1000.0
  return if (seconds <= 0) 0.0 else distanceM(earlier.lat, earlier.lon, lat, lon) / seconds
}
