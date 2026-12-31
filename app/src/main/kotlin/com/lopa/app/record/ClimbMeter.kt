package com.lopa.app.record

import com.lopa.app.data.ActivityType
import kotlin.math.exp
import kotlin.math.roundToInt

/** Metres up, and over how many hills. */
data class Climb(val meters: Int = 0, val hills: Int = 0)

/** Adds up the way uphill. The height from GPS sways, so it is smoothed and small waves are left out. */
class ClimbMeter {
  private var smooth = 0.0
  private var lastMs: Long? = null
  private var low = 0.0
  private var high = 0.0
  private var goingUp = false
  private var finishedM = 0.0
  private var hills = 0

  val climb: Climb
    get() = Climb((finishedM + if (goingUp) high - low else 0.0).roundToInt(), hills)

  fun add(ms: Long, heightM: Double) {
    val before = lastMs
    lastMs = ms
    if (before == null) {
      smooth = heightM
      low = heightM
      return
    }
    smooth += (heightM - smooth) * (1 - exp(-(ms - before).coerceAtLeast(0) / SMOOTH_MS))
    if (goingUp) {
      high = maxOf(high, smooth)
      if (smooth < high - WAVE_M) {
        finishedM += high - low
        goingUp = false
        low = smooth
      }
    } else {
      low = minOf(low, smooth)
      if (smooth > low + WAVE_M) {
        goingUp = true
        hills++
        high = smooth
      }
    }
  }

  private companion object {
    const val SMOOTH_MS = 20_000.0
    const val WAVE_M = 5.0
  }
}

/** Roughly what the way took. Running costs more than walking the same distance. */
fun energyKcal(activity: ActivityType, distanceM: Double, weightKg: Int): Int {
  val perKgAndKm = if (activity == ActivityType.RUN) 1.0 else .75
  return (perKgAndKm * weightKg * distanceM / 1_000).roundToInt()
}
