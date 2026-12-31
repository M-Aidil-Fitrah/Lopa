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
  val byDay = recordings.groupBy { it.date(zone) }
  // The sensor may still hold back the last steps of a recording.
  fun steps(date: LocalDate) =
    maxOf(days[date]?.steps ?: 0, byDay[date].orEmpty().sumOf { it.steps })
  fun reached(date: LocalDate): Boolean {
    val wanted = if (date == today) goal else days[date]?.goal ?: goal
    return steps(date) >= wanted
  }
  val ofToday = byDay[today].orEmpty()
  val stride = strideOf(recordings)
  val unrecorded = steps(today) - ofToday.sumOf { it.steps }
  val runs = ofToday.filter { it.activity == ActivityType.RUN }
  val before = generateSequence(today.minusDays(1)) { it.minusDays(1) }.takeWhile(::reached).count()
  return WalkDay(
    steps = steps(today),
    goal = goal,
    distanceM = ofToday.sumOf { it.distanceM } + unrecorded * stride,
    goalM = goal * stride,
    activeMin = (days[today]?.activeSec ?: 0) / 60,
    streak = before + if (reached(today)) 1 else 0,
    week = (0L..6L).map { today.monday().plusDays(it) }.map { it to steps(it) },
    hours =
      (days[today]?.hours ?: List(24) { 0 }).mapIndexed { hour, steps ->
        val fromMs = today.atTime(hour, 0).atZone(zone).toInstant()
        HourSteps(hour, steps, runs.sumOf { it.stepsIn(fromMs) }.coerceAtMost(steps))
      },
    run = runs.maxByOrNull { it.startedAtMs },
  )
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
