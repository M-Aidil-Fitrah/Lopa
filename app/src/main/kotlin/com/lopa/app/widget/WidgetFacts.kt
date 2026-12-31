package com.lopa.app.widget

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.history.weekOf
import com.lopa.app.progress.WeekGoal
import com.lopa.app.steps.StepDay
import com.lopa.app.steps.streakNow
import com.lopa.app.steps.walkDay
import java.time.LocalDate
import java.time.ZoneId

/** What the widgets say. The [lanes] are the ones of the home screen, from the outside in. */
data class WidgetFacts(
  val activity: ActivityType,
  val distanceM: Double,
  val goalM: Int?,
  val lanes: List<Float>,
  val activeDays: Int,
  val streak: Int,
  /** Null when the phone does not count steps, or may not. */
  val steps: Int?,
  val stepGoal: Int,
)

/** [days] is null when the phone does not count steps. */
fun widgetFacts(
  recordings: List<RecordingEntity>,
  weekGoal: WeekGoal,
  days: Map<LocalDate, StepDay>?,
  stepGoal: Int,
  activity: ActivityType,
  today: LocalDate,
  zone: ZoneId,
): WidgetFacts {
  val week = weekOf(recordings, today, zone, weekGoal)
  val other = if (activity == ActivityType.RUN) ActivityType.WALK else ActivityType.RUN
  return WidgetFacts(
    activity = activity,
    distanceM = week.now.distanceM(activity),
    goalM = week.goalM(activity),
    lanes = listOf(week.fill(activity), week.fill(other), week.timeFill, week.activeDays / 7f),
    activeDays = week.activeDays,
    streak = days?.let { streakNow(today, it, recordings, stepGoal, zone).days } ?: 0,
    steps = days?.let { walkDay(it, recordings, today, stepGoal, zone).steps },
    stepGoal = stepGoal,
  )
}
