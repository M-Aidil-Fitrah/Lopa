package com.lopa.app.history

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.monday
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** One day in the calendar. [share] is 0 without a recording and 1 on the longest day. */
data class HistoryDay(
  val date: LocalDate,
  val distanceM: Double = 0.0,
  val activity: ActivityType? = null,
  val share: Float = 0f,
)

data class HistoryWeek(
  val monday: LocalDate,
  val distanceM: Double,
  val recordings: List<RecordingEntity>,
)

data class History(
  val monthDistanceM: Double,
  val monthCount: Int,
  val days: List<HistoryDay>,
  val weeks: List<HistoryWeek>,
)

/** Groups [recordings], newest first, for the month of [today]. [only] leaves out the other kind. */
fun historyOf(
  recordings: List<RecordingEntity>,
  only: ActivityType?,
  today: LocalDate,
  zone: ZoneId,
): History {
  val shown = recordings.filter { only == null || it.activity == only }
  val month = YearMonth.from(today)
  val byDay = shown.groupBy { it.date(zone) }.filterKeys { YearMonth.from(it) == month }
  return History(
    monthDistanceM = byDay.values.sumOf { it.distanceM() },
    monthCount = byDay.values.sumOf { it.size },
    days = daysOf((1..month.lengthOfMonth()).map(month::atDay), byDay),
    weeks =
      shown
        .groupBy { it.date(zone).monday() }
        .map { (monday, ofWeek) -> HistoryWeek(monday, ofWeek.distanceM(), ofWeek) }
        .sortedByDescending { it.monday },
  )
}

/** One entry for each of [dates]. The longest of them has the full size. */
internal fun daysOf(
  dates: List<LocalDate>,
  byDay: Map<LocalDate, List<RecordingEntity>>,
): List<HistoryDay> {
  val longestM = dates.maxOfOrNull { byDay[it].orEmpty().distanceM() } ?: 0.0
  val fullSizeM = longestM.coerceAtLeast(SMALLEST_FULL_SIZE_M)
  return dates.map { date ->
    val ofDay = byDay[date] ?: return@map HistoryDay(date)
    val distanceM = ofDay.distanceM()
    val longer = ofDay.groupBy { it.activity }.maxBy { it.value.distanceM() }.key
    HistoryDay(date, distanceM, longer, share = (distanceM / fullSizeM).toFloat())
  }
}

internal fun RecordingEntity.date(zone: ZoneId): LocalDate =
  Instant.ofEpochMilli(startedAtMs).atZone(zone).toLocalDate()

private fun List<RecordingEntity>.distanceM() = sumOf { it.distanceM }

/** A month with only short walks does not show them as if they were long. */
private const val SMALLEST_FULL_SIZE_M = 5_000.0
