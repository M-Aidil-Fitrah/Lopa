package com.lopa.app.weather

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** The weather at [atMs]. The rain is that of the hour before. */
@Serializable
data class WeatherHour(
  val atMs: Long,
  val temperature: Double,
  /** With the damp air and the wind. */
  val feels: Double,
  val rainPercent: Int,
)

enum class Rain {
  DRY,
  MAYBE,
  WET,
}

data class BestHour(val time: LocalTime, val temperature: Int, val rain: Rain)

/** When it is best to be outside for an hour on [date], after [now] and not in the night. */
fun bestHour(hours: List<WeatherHour>, date: LocalDate, zone: ZoneId, now: Instant): BestHour? {
  val byTime = hours.associateBy { it.atMs }
  fun at(time: LocalTime): Instant = date.atTime(time).atZone(zone).toInstant()
  return generateSequence(EARLIEST) { it.plusMinutes(30) }
    .takeWhile { it <= LATEST }
    .filter { at(it) >= now }
    .mapNotNull { time ->
      val half = Duration.ofMinutes(time.minute.toLong())
      val from = byTime[(at(time) - half).toEpochMilli()] ?: return@mapNotNull null
      val to = byTime[from.atMs + HOUR_MS] ?: return@mapNotNull null
      val after = if (half.isZero) to else byTime[to.atMs + HOUR_MS] ?: return@mapNotNull null
      val share = half.toMinutes() / 60.0
      val rain = maxOf(to.rainPercent, after.rainPercent)
      val feels = from.feels + (to.feels - from.feels) * share
      val degrees = from.temperature + (to.temperature - from.temperature) * share
      val best = BestHour(time, degrees.roundToInt(), rainOf(rain))
      best to feels + rain * DEGREES_PER_PERCENT
    }
    .minByOrNull { it.second }
    ?.first
}

private fun rainOf(percent: Int) =
  when {
    percent < 30 -> Rain.DRY
    percent < 60 -> Rain.MAYBE
    else -> Rain.WET
  }

private val EARLIEST = LocalTime.of(4, 30)
private val LATEST = LocalTime.of(20, 0)
private const val HOUR_MS = 3_600_000L

/** Certain rain is as bad as twenty degrees more. */
private const val DEGREES_PER_PERCENT = .2
