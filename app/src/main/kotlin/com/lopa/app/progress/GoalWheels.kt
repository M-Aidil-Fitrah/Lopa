package com.lopa.app.progress

import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.HALF_MARATHON
import com.lopa.app.data.RaceDistance.ONE_KM
import com.lopa.app.data.RaceDistance.TEN_KM
import kotlin.math.roundToLong

/** What the two wheels of a time goal can show, and how long one step on each of them is. */
class GoalWheels(val big: List<Int>, val small: List<Int>, val bigMs: Long, val smallMs: Long) {
  /** The time at two positions on the wheels. */
  fun ms(big: Int, small: Int): Long = this.big[big] * bigMs + this.small[small] * smallMs

  /** The positions that come closest to a time. */
  fun positionOf(ms: Long): Pair<Int, Int> {
    val stepMs = bigMs / small.size
    val steps = (ms.toDouble() / stepMs).roundToLong()
    val index = steps - big.first() * small.size
    val inside = index.coerceIn(0, big.size * small.size - 1L).toInt()
    return inside / small.size to inside % small.size
  }
}

private fun minutesAndSeconds(minutes: IntRange) =
  GoalWheels(minutes.toList(), (0..55 step 5).toList(), 60_000, 1_000)

private val oneKm = minutesAndSeconds(2..15)
private val fiveKm = minutesAndSeconds(12..60)
private val tenKm = minutesAndSeconds(26..99)
private val halfMarathon = GoalWheels((0..4).toList(), (0..59).toList(), 3_600_000, 60_000)

/** Hours and minutes for half a marathon, minutes and seconds for anything shorter. */
val RaceDistance.wheels: GoalWheels
  get() =
    when (this) {
      ONE_KM -> oneKm
      FIVE_KM -> fiveKm
      TEN_KM -> tenKm
      HALF_MARATHON -> halfMarathon
    }

/** A round time a few percent faster than the record, or an easy pace while there is none. */
fun RaceDistance.suggestedMs(recordMs: Long?): Long {
  val wishMs = recordMs?.let { (it * CLOSE_BY).toLong() } ?: (EASY_MS_PER_M * meters).toLong()
  val roundMs =
    when {
      this == HALF_MARATHON -> 60_000L
      wishMs >= 10 * 60_000 -> 30_000L
      else -> 5_000L
    }
  val (big, small) = wheels.positionOf(wishMs / roundMs * roundMs)
  return wheels.ms(big, small)
}

private const val CLOSE_BY = .97
private const val EASY_MS_PER_M = 360

/** What a week can have as its goal. Zero stands for no goal. */
val weekKilometres: List<Int> = (0..40).toList() + (45..150 step 5)
val weekMinutes: List<Int> = (0..900 step 15).toList()
