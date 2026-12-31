package com.lopa.app.training

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RecordingEntity
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.recordsOf
import kotlin.math.abs
import kotlin.math.ln

/** A pace that means something to the runner, with where it comes from. */
data class PaceChoice(
  val paceSecPerKm: Int,
  val goal: TimeGoal? = null,
  val record: Effort? = null,
  val run: RecordingEntity? = null,
)

/** How fast Kilo could run [distanceM]. [recordings] has the latest one first. */
fun paceChoices(
  distanceM: Int,
  goals: List<TimeGoal>,
  efforts: List<Effort>,
  recordings: List<RecordingEntity>,
): List<PaceChoice> {
  fun far(meters: Double) = abs(ln(meters / distanceM))
  fun pace(ms: Long, meters: Double) = (ms / meters).toInt()
  val goal = goals.minByOrNull { far(it.distance.meters) }
  val record = recordsOf(efforts).values.minByOrNull { far(it.distance.meters) }
  val run = recordings.find { it.activity == ActivityType.RUN && it.distanceM >= SHORTEST_RUN_M }
  return listOfNotNull(
    goal?.let { PaceChoice(pace(it.movingMs, it.distance.meters), goal = it) },
    record?.let { PaceChoice(pace(it.movingMs, it.distance.meters), record = it) },
    run?.let { PaceChoice(pace(it.movingMs, it.distanceM), run = it) },
  )
}

/** The pace of a shorter one says little. */
private const val SHORTEST_RUN_M = 500
