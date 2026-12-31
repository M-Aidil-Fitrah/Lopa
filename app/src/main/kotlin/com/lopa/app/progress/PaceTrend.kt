package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.monday
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.history.date
import java.time.LocalDate
import java.time.ZoneId

enum class TrendSpan {
  EIGHT_WEEKS,
  SIX_MONTHS,
  YEAR,
}

/** The first day of every week or month in the span, up to the current one. */
fun TrendSpan.starts(today: LocalDate): List<LocalDate> =
  when (this) {
    TrendSpan.EIGHT_WEEKS -> weeks(today, 8)
    TrendSpan.SIX_MONTHS -> weeks(today, 26)
    TrendSpan.YEAR -> (11L downTo 0).map { today.withDayOfMonth(1).minusMonths(it) }
  }

/** The pace of all runs of a week or month together. [at] is 0 at the start of the chart and 1 at its end. */
data class PacePoint(val from: LocalDate, val at: Float, val secPerKm: Int)

/** Weeks and months without a run have no point. [isCurrent] tells whether the last point is now. */
data class PaceTrend(val points: List<PacePoint>, val isCurrent: Boolean) {
  /** How many seconds per kilometre faster than at the start. Negative when slower. */
  val gainSec: Int = if (points.isEmpty()) 0 else points.first().secPerKm - points.last().secPerKm
}

fun paceTrend(
  recordings: List<RecordingEntity>,
  span: TrendSpan,
  today: LocalDate,
  zone: ZoneId,
): PaceTrend {
  val starts = span.starts(today)
  val runs =
    recordings
      .filter { it.activity == ActivityType.RUN }
      .groupBy { run ->
        val date = run.date(zone)
        if (span == TrendSpan.YEAR) date.withDayOfMonth(1) else date.monday()
      }
  val points =
    starts.mapIndexedNotNull { index, start ->
      val all = runs[start].orEmpty()
      val pace = paceSecPerKm(all.sumOf { it.distanceM }, all.sumOf { it.movingMs })
      pace?.let { PacePoint(start, index / (starts.size - 1f), it) }
    }
  return PaceTrend(points, isCurrent = points.lastOrNull()?.from == starts.last())
}

private fun weeks(today: LocalDate, count: Int) =
  (count - 1L downTo 0).map { today.monday().minusWeeks(it) }
