package com.lopa.app.history

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.monday
import com.lopa.app.progress.WeekGoal
import java.time.LocalDate
import java.time.ZoneId

data class WeekTotals(val runM: Double, val walkM: Double, val movingMs: Long) {
  fun distanceM(activity: ActivityType): Double = if (activity == ActivityType.RUN) runM else walkM
}

/** This week next to its goal, or to last week without one. [days] runs from Monday to Sunday. */
data class Week(
  val now: WeekTotals,
  val before: WeekTotals,
  val activeDays: Int,
  val days: List<HistoryDay>,
  val goal: WeekGoal = WeekGoal(),
) {
  fun goalM(activity: ActivityType): Int? =
    if (activity == ActivityType.RUN) goal.runM else goal.walkM

  /** How far along the lane this week is, where the end of the lane is the goal or last week. */
  fun fill(activity: ActivityType): Float {
    val endM =
      goalM(activity)?.toDouble() ?: before.distanceM(activity).coerceAtLeast(SHORTEST_LANE_M)
    return (now.distanceM(activity) / endM).coerceAtMost(1.0).toFloat()
  }

  val timeFill: Float
    get() {
      val endMs = goal.movingMs ?: before.movingMs.coerceAtLeast(SHORTEST_LANE_MS)
      return (now.movingMs.toFloat() / endMs).coerceAtMost(1f)
    }

  /** The distance at the end of the lane, or null without a goal and without a last week. */
  fun flagM(activity: ActivityType): Double? =
    goalM(activity)?.toDouble() ?: before.distanceM(activity).takeIf { it > 0 }

  private companion object {
    /** One short walk last week does not fill the lane at the first step. */
    const val SHORTEST_LANE_M = 5_000.0
    const val SHORTEST_LANE_MS = 30 * 60_000L
  }
}

fun weekOf(
  recordings: List<RecordingEntity>,
  today: LocalDate,
  zone: ZoneId,
  goal: WeekGoal = WeekGoal(),
): Week {
  val byDay = recordings.groupBy { it.date(zone) }
  fun week(monday: LocalDate) = (0L..6L).map { monday.plusDays(it) }
  fun totals(monday: LocalDate): WeekTotals {
    val all = week(monday).flatMap { byDay[it].orEmpty() }
    return WeekTotals(
      runM = all.filter { it.activity == ActivityType.RUN }.sumOf { it.distanceM },
      walkM = all.filter { it.activity == ActivityType.WALK }.sumOf { it.distanceM },
      movingMs = all.sumOf { it.movingMs },
    )
  }
  val monday = today.monday()
  val dates = week(monday)
  return Week(
    now = totals(monday),
    before = totals(monday.minusWeeks(1)),
    activeDays = dates.count { it in byDay },
    days = daysOf(dates, byDay),
    goal = goal,
  )
}
