package com.lopa.app.record

data class GpsPoint(
  val elapsedMs: Long,
  val wallMs: Long,
  val lat: Double,
  val lon: Double,
  val altM: Double?,
  val accuracyM: Float,
  val speedMps: Float?,
)

/** Points less accurate than this do not count towards distance. */
internal const val MAX_ACCURACY_M = 25f

/** Turns raw GPS points into distance, leaving out noise, jumps and paused stretches. */
class PointFilter {
  private var counted: GpsPoint? = null
  private var latest: GpsPoint? = null
  private var rejectedInARow = 0

  /** Metres counted from steps since GPS last moved on. */
  var bridgedM = 0.0
    private set

  val isBridging: Boolean
    get() = bridgedM > 0

  /** When GPS last moved on far enough to count, or null before the first point. */
  val movedOnAtMs: Long?
    get() = counted?.elapsedMs

  /** How far the newest point is from the last one that counted. */
  val reachM: Double
    get() = counted?.let { from -> latest?.distanceTo(from) } ?: 0.0

  /** Returns the metres this point adds to the run. */
  fun add(p: GpsPoint): Double {
    if (p.accuracyM > MAX_ACCURACY_M) return 0.0
    val from = counted
    val previous = latest
    if (from == null || previous == null) {
      moveTo(p)
      return 0.0
    }
    if (p.elapsedMs <= previous.elapsedMs) return 0.0

    val seconds = (p.elapsedMs - previous.elapsedMs) / 1000.0
    if (previous.distanceTo(p) / seconds > MAX_SPEED_MPS) {
      rejectedInARow++
      if (rejectedInARow == REJECTS_BEFORE_MOVING) moveTo(p)
      return 0.0
    }
    latest = p
    rejectedInARow = 0

    val step = from.distanceTo(p)
    if (step < MIN_STEP_M) return 0.0
    val added = (step - bridgedM).coerceAtLeast(0.0)
    counted = p
    bridgedM = 0.0
    return added
  }

  /** Remembers metres already counted from steps, so the way back to GPS is not counted twice. */
  fun bridge(meters: Double) {
    bridgedM += meters
  }

  /** Call when resuming, so the distance covered while paused is not counted. */
  fun resetAnchor() {
    counted = null
    latest = null
    rejectedInARow = 0
    bridgedM = 0.0
  }

  private fun moveTo(p: GpsPoint) {
    counted = p
    latest = p
    rejectedInARow = 0
    bridgedM = 0.0
  }

  private companion object {
    const val MAX_SPEED_MPS = 12.0
    const val MIN_STEP_M = 4.0
    const val REJECTS_BEFORE_MOVING = 3
  }
}

private fun GpsPoint.distanceTo(other: GpsPoint): Double = distanceM(lat, lon, other.lat, other.lon)
