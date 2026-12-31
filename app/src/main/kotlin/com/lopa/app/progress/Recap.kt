package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import java.time.Month
import java.time.ZoneId

/** A year of running, or of walking for someone who did not run in it. */
data class Recap(
  val year: Int,
  val main: ActivityType,
  val distanceM: Double,
  val times: Int,
  val movingMs: Long,
  val walkM: Double,
  /** The metres of every month, from January on. */
  val months: List<Double>,
) {
  /** The month with the most metres. Null when there are none. */
  val best: Month? = months.indices.maxBy { months[it] }.takeIf { months[it] > 0 }?.let { Month.of(it + 1) }
}

fun recapOf(recordings: List<RecordingEntity>, year: Int, zone: ZoneId): Recap {
  val (runs, walks) =
    recordings.filter { it.start(zone).year == year }.partition { it.activity == ActivityType.RUN }
  val main = if (runs.isEmpty() && walks.isNotEmpty()) ActivityType.WALK else ActivityType.RUN
  val counted = if (main == ActivityType.RUN) runs else walks
  val byMonth = counted.groupBy { it.start(zone).month }
  return Recap(
    year,
    main,
    distanceM = counted.sumOf { it.distanceM },
    times = counted.size,
    movingMs = counted.sumOf { it.movingMs },
    walkM = walks.sumOf { it.distanceM },
    months = Month.entries.map { month -> byMonth[month].orEmpty().sumOf { it.distanceM } },
  )
}

/** The years with a recording, oldest first. */
fun yearsOf(recordings: List<RecordingEntity>, zone: ZoneId): List<Int> =
  recordings.map { it.start(zone).year }.distinct().sorted()
