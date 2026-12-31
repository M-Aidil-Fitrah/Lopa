package com.lopa.app.format

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val indonesian = Locale.forLanguageTag("id")

enum class DayPart {
  MORNING,
  NOON,
  AFTERNOON,
  NIGHT,
}

fun dayPart(ms: Long, zone: ZoneId): DayPart =
  when (at(ms, zone).hour) {
    in 4..10 -> DayPart.MORNING
    in 11..14 -> DayPart.NOON
    in 15..17 -> DayPart.AFTERNOON
    else -> DayPart.NIGHT
  }

/** "Rabu 30 Desember, 05.24", with the year when it is not this year. */
fun formatFullDate(ms: Long, today: LocalDate, zone: ZoneId): String {
  val start = at(ms, zone)
  return (if (start.year == today.year) fullDate else fullDateWithYear).format(start)
}

/** Short date for a list grouped by week: a day name for the last two weeks, a date before that. */
fun formatRowDate(ms: Long, today: LocalDate, zone: ZoneId, todayWord: String): String {
  val start = at(ms, zone)
  val date = start.toLocalDate()
  return when {
    date == today -> "$todayWord, ${time.format(start)}"
    date >= today.monday().minusWeeks(1) -> dayAndTime.format(start)
    date.year == today.year -> shortDate.format(start)
    else -> shortDateWithYear.format(start)
  }
}

/** "8 sampai 14 Des" */
fun formatWeek(monday: LocalDate, today: LocalDate): String {
  val sunday = monday.plusDays(6)
  val end = (if (sunday.year == today.year && monday.year == today.year) dayMonth else dayMonthYear).format(sunday)
  val start =
    when {
      monday.year != sunday.year -> dayMonthYear.format(monday)
      monday.month != sunday.month -> dayMonth.format(monday)
      else -> monday.dayOfMonth.toString()
    }
  return "$start sampai $end"
}

/** "Jumat" */
fun formatDayName(date: LocalDate): String = dayName.format(date)

fun formatDay(date: LocalDate): String = dayFullMonth.format(date)

/** "awal Oktober" */
fun formatPartOfMonth(date: LocalDate, today: LocalDate): String {
  val part =
    when (date.dayOfMonth) {
      in 1..10 -> "awal"
      in 11..20 -> "pertengahan"
      else -> "akhir"
    }
  val month = formatMonth(date)
  return if (date.year == today.year) "$part $month" else "$part $month ${date.year}"
}

/** "12 Desember" */
fun formatRecordDate(ms: Long, today: LocalDate, zone: ZoneId, todayWord: String): String {
  val date = at(ms, zone).toLocalDate()
  return when {
    date == today -> todayWord
    date.year == today.year -> dayFullMonth.format(date)
    else -> dayMonthYear.format(date)
  }
}

/** "12 Okt" */
fun formatShortRecordDate(ms: Long, today: LocalDate, zone: ZoneId, todayWord: String): String {
  val date = at(ms, zone).toLocalDate()
  return when {
    date == today -> todayWord
    date.year == today.year -> dayMonth.format(date)
    else -> dayMonthYear.format(date)
  }
}

/** "05.30" */
fun formatTime(at: LocalTime): String = time.format(at)

/** "9 Nov" */
fun formatShortDay(date: LocalDate): String = dayMonth.format(date)

/** "Nov" */
fun formatShortMonth(date: LocalDate): String = shortMonth.format(date)

fun formatMonth(date: LocalDate): String = date.month.getDisplayName(TextStyle.FULL_STANDALONE, indonesian)

/** "Sen" to "Min" */
val weekdays: List<String> =
  DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT_STANDALONE, indonesian) }

fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

private fun at(ms: Long, zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(zone)

private fun pattern(text: String) = DateTimeFormatter.ofPattern(text, indonesian)

private val time = pattern("HH.mm")
private val dayAndTime = pattern("EEEE, HH.mm")
private val fullDate = pattern("EEEE d MMMM, HH.mm")
private val fullDateWithYear = pattern("EEEE d MMMM yyyy, HH.mm")
private val shortDate = pattern("EEE d MMM, HH.mm")
private val shortDateWithYear = pattern("EEE d MMM yyyy, HH.mm")
private val dayName = pattern("EEEE")
private val dayFullMonth = pattern("d MMMM")
private val shortMonth = pattern("LLL")
private val dayMonth = pattern("d MMM")
private val dayMonthYear = pattern("d MMM yyyy")
