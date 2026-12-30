package com.lopa.app.record

/** Tells from GPS speed and steps whether the runner has stopped, and when they move again. */
class MovementDetector {
  private val gps = Streak()
  private val steps = Streak()
  private var lastSignMs = 0L
  private var gpsKnownUntilMs = 0L
  private var previous: GpsPoint? = null
  private var stepsWork = false

  /** Forgets earlier signs. Call whenever the recording starts, stops or continues. */
  fun reset(nowMs: Long) {
    lastSignMs = nowMs
    gpsKnownUntilMs = nowMs
    gps.clear()
    steps.clear()
  }

  fun onPoint(p: GpsPoint) {
    if (p.accuracyM > MAX_ACCURACY_M) return
    // Nobody knows what happened while GPS was away, so do not call it standing still.
    if (!stepsWork && p.elapsedMs - gpsKnownUntilMs > GPS_FRESH_MS) lastSignMs = p.elapsedMs
    val speed = p.speedMps?.toDouble() ?: previous?.let { p.speedFrom(it) } ?: 0.0
    previous = p
    gpsKnownUntilMs = p.elapsedMs
    if (speed < MOVING_MPS) {
      gps.clear()
    } else {
      gps.add(p.elapsedMs)
      lastSignMs = maxOf(lastSignMs, p.elapsedMs)
    }
  }

  fun onStep(elapsedMs: Long) {
    stepsWork = true
    steps.add(elapsedMs)
    lastSignMs = maxOf(lastSignMs, elapsedMs)
  }

  /** When the runner stopped, or null while they move or when it is impossible to tell. */
  fun stillSince(nowMs: Long): Long? {
    val known = stepsWork || nowMs - gpsKnownUntilMs <= GPS_FRESH_MS
    return lastSignMs.takeIf { known && nowMs - it > STILL_AFTER_MS }
  }

  /** When the runner started moving again, or null while there are not enough signs of it. */
  fun movingAgainSince(): Long? = listOfNotNull(gps.sinceMs(), steps.sinceMs()).minOrNull()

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
    const val GPS_FRESH_MS = 3_000
    const val MAX_PAUSE_MS = 3_000
    const val SIGNS_NEEDED = 2
  }
}

private fun GpsPoint.speedFrom(earlier: GpsPoint): Double {
  val seconds = (elapsedMs - earlier.elapsedMs) / 1000.0
  return if (seconds <= 0) 0.0 else distanceM(earlier.lat, earlier.lon, lat, lon) / seconds
}
