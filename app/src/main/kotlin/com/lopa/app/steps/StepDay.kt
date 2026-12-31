package com.lopa.app.steps

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable

/**
 * The steps of one day, recorded or not, by the hour. This also lies on the server as it is, so a
 * name never changes. [reading] is where the counter of the phone was last, on the newest day only.
 */
@Serializable
data class StepDay(
  val hours: List<Int> = List(24) { 0 },
  val activeSec: Int = 0,
  val goal: Int = DEFAULT_STEP_GOAL,
  val reading: StepReading? = null,
) {
  val steps: Int
    get() = hours.sum()

  fun withSteps(hour: Int, steps: Int, activeSec: Int) =
    copy(
      hours = hours.mapIndexed { index, before -> if (index == hour) before + steps else before },
      activeSec = this.activeSec + activeSec,
    )
}

/** What the step counter of a [phone] said. It starts at zero with every [boot]. */
@Serializable
data class StepReading(val phone: String, val boot: Int, val counter: Long, val atMs: Long)

const val DEFAULT_STEP_GOAL = 8_000

/** The days that change with [reading]. A day that is not there yet gets [goal]. */
fun Map<LocalDate, StepDay>.withReading(
  reading: StepReading,
  bootedAtMs: Long,
  goal: Int,
  zone: ZoneId,
): Map<LocalDate, StepDay> {
  val changed = mutableMapOf<LocalDate, StepDay>()
  fun day(date: LocalDate) = changed[date] ?: this[date] ?: StepDay(goal = goal)
  val last = entries.filter { it.value.reading?.phone == reading.phone }.maxByOrNull { it.key }
  last?.value?.reading?.let { before ->
    // Only one day has the reading, so nothing is counted from it twice.
    changed[last.key] = last.value.copy(reading = null)
    val goesOn = before.boot == reading.boot && reading.counter >= before.counter
    val fromMs = if (goesOn) before.atMs else maxOf(before.atMs, bootedAtMs)
    val steps = if (goesOn) reading.counter - before.counter else reading.counter
    for (piece in shared(steps, fromMs, reading.atMs, zone)) {
      changed[piece.date] = day(piece.date).withSteps(piece.hour, piece.steps, piece.activeSec)
    }
  }
  val today = Instant.ofEpochMilli(reading.atMs).atZone(zone).toLocalDate()
  changed[today] = day(today).copy(reading = reading)
  return changed
}

private class Piece(val date: LocalDate, val hour: Int, val steps: Int, val activeSec: Int)

/**
 * Shares [steps] evenly between the hours they fell in. After a long gap they belong to its end:
 * Android puts a phone that lies still to sleep, and it wakes up once it is carried.
 */
private fun shared(steps: Long, fromMs: Long, toMs: Long, zone: ZoneId): List<Piece> {
  if (steps <= 0) return emptyList()
  val gapMs = (toMs - fromMs).coerceAtLeast(0)
  // The clock was turned back, so the time in between is unknown.
  if (gapMs == 0L) {
    val at = Instant.ofEpochMilli(toMs).atZone(zone)
    return listOf(Piece(at.toLocalDate(), at.hour, steps.coerceAtMost(MOST_AT_ONCE).toInt(), 0))
  }
  val possible = steps.coerceAtMost(gapMs * MOST_PER_SEC / 1_000)
  val spanMs = minOf(gapMs, maxOf(HALF_HOUR_MS, possible * 60_000 / FEWEST_PER_MIN))
  val startMs = toMs - spanMs
  val pieces = mutableListOf<Piece>()
  var atMs = startMs
  var given = 0L
  while (atMs < toMs) {
    val at = Instant.ofEpochMilli(atMs).atZone(zone)
    val nextHour = at.toLocalDate().atTime(at.hour, 0).atZone(zone).plusHours(1)
    val endMs = minOf(toMs, maxOf(nextHour.toInstant().toEpochMilli(), atMs + 1))
    val until = (possible * (endMs - startMs).toDouble() / spanMs).roundToLong()
    val part = (until - given).toInt()
    val activeSec = minOf(part * 60L / ACTIVE_PER_MIN, (endMs - atMs) / 1_000).toInt()
    pieces += Piece(at.toLocalDate(), at.hour, part, activeSec)
    given = until
    atMs = endMs
  }
  return pieces
}

private const val HALF_HOUR_MS = 30 * 60_000L
private const val MOST_PER_SEC = 5
private const val MOST_AT_ONCE = 5_000L
private const val FEWEST_PER_MIN = 20
private const val ACTIVE_PER_MIN = 100
