package com.lopa.app.steps

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.monday
import com.lopa.app.history.date
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** The steps of an hour, and how many of them belong to a run. */
data class HourSteps(val hour: Int, val steps: Int, val runSteps: Int)

/** Everything about walking today. [run] is the last run of the day. */
data class WalkDay(
  val steps: Int,
  val goal: Int,
  val distanceM: Double,
  val goalM: Double,
  val activeMin: Int,
  val streak: Int,
  val week: List<Pair<LocalDate, Int>>,
  val hours: List<HourSteps>,
  val run: RecordingEntity?,
) {
  val runSteps: Int = hours.sumOf { it.runSteps }
}

fun walkDay(
  days: Map<LocalDate, StepDay>,
  recordings: List<RecordingEntity>,
  today: LocalDate,
  goal: Int,
  zone: ZoneId,
): WalkDay {
  val counted = Counted(days, recordings, zone)
  fun steps(date: LocalDate) = counted.steps(date)
  val ofToday = counted.byDay[today].orEmpty()
  val stride = strideOf(recordings)
  val unrecorded = steps(today) - ofToday.sumOf { it.steps }
  val runs = ofToday.filter { it.activity == ActivityType.RUN }
  val before = counted.streakUntil(today.minusDays(1), goal)
  return WalkDay(
    steps = steps(today),
    goal = goal,
    distanceM = ofToday.sumOf { it.distanceM } + unrecorded * stride,
    goalM = goal * stride,
    activeMin = (days[today]?.activeSec ?: 0) / 60,
    streak = before + if (steps(today) >= goal) 1 else 0,
    week = (0L..6L).map { today.monday().plusDays(it) }.map { it to steps(it) },
    hours =
      (days[today]?.hours ?: List(24) { 0 }).mapIndexed { hour, steps ->
        val fromMs = today.atTime(hour, 0).atZone(zone).toInstant()
        HourSteps(hour, steps, runs.sumOf { it.stepsIn(fromMs) }.coerceAtMost(steps))
      },
    run = runs.maxByOrNull { it.startedAtMs },
  )
}

/** Days in a row that reached their goal. */
data class Streak(
  val days: Int,
  /** The last day of the streak before it that was as long. Null when there was none. */
  val longestSince: LocalDate?,
  /** The most days there ever were in a row until then. */
  val best: Int,
)

/** The streak that [date] belongs to, as it was on that day. Null when the day missed its goal. */
fun streakOn(
  date: LocalDate,
  days: Map<LocalDate, StepDay>,
  recordings: List<RecordingEntity>,
  goal: Int,
  zone: ZoneId,
): Streak? {
  val counted = Counted(days, recordings, zone)
  val now = counted.streakUntil(date, goal).takeIf { it > 0 } ?: return null
  var best = now
  var longestSince: LocalDate? = null
  var at = date.minusDays(now.toLong())
  while (at >= counted.first) {
    val before = counted.streakUntil(at, goal)
    if (before >= now && longestSince == null) longestSince = at
    best = maxOf(best, before)
    at = at.minusDays(maxOf(before, 1).toLong())
  }
  return Streak(now, longestSince, best)
}

/** The streak that is going on. A day that is not over yet does not end it. */
fun streakNow(
  today: LocalDate,
  days: Map<LocalDate, StepDay>,
  recordings: List<RecordingEntity>,
  goal: Int,
  zone: ZoneId,
): Streak {
  val counted = Counted(days, recordings, zone)
  streakOn(today, days, recordings, goal, zone)?.let { return it }
  val yesterday = today.minusDays(1)
  streakOn(yesterday, days, recordings, goal, zone)?.let { return it }
  var best = 0
  var at = yesterday
  while (at >= counted.first) {
    val before = counted.streakUntil(at, goal)
    best = maxOf(best, before)
    at = at.minusDays(maxOf(before, 1).toLong())
  }
  return Streak(0, null, best)
}

private class Counted(
  private val days: Map<LocalDate, StepDay>,
  recordings: List<RecordingEntity>,
  zone: ZoneId,
) {
  val byDay = recordings.groupBy { it.date(zone) }
  val first: LocalDate = (days.keys + byDay.keys).minOrNull() ?: LocalDate.MAX

  /** The sensor may still hold back the last steps of a recording. */
  fun steps(date: LocalDate): Int =
    maxOf(days[date]?.steps ?: 0, byDay[date].orEmpty().sumOf { it.steps })

  /** How many days in a row reached their goal, up to and with [date]. */
  fun streakUntil(date: LocalDate, goal: Int): Int =
    generateSequence(date) { it.minusDays(1) }
      .takeWhile { it >= first && steps(it) >= (days[it]?.goal ?: goal) }
      .count()
}

/** The part of the steps that fell into the hour after [from], when they were spread evenly. */
private fun RecordingEntity.stepsIn(from: Instant): Int {
  val startMs = startedAtMs
  val endMs = maxOf(endedAtMs ?: startMs, startMs + 1)
  val hourMs = from.toEpochMilli()
  val sharedMs = minOf(endMs, hourMs + 3_600_000) - maxOf(startMs, hourMs)
  return if (sharedMs <= 0) 0 else (steps * sharedMs.toDouble() / (endMs - startMs)).roundToInt()
}

/** Metres in a step, from the last walks that were long enough to tell. */
private fun strideOf(recordings: List<RecordingEntity>): Double {
  val walks =
    recordings
      .filter { it.activity == ActivityType.WALK && it.steps >= 500 && it.distanceM >= 300 }
      .take(10)
  if (walks.isEmpty()) return USUAL_STRIDE_M
  return (walks.sumOf { it.distanceM } / walks.sumOf { it.steps }).coerceIn(.4, 1.0)
}

const val USUAL_STRIDE_M = .72
