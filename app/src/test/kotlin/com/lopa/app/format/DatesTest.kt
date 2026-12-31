package com.lopa.app.format

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DatesTest {

  private val zone = ZoneId.of("Asia/Jakarta")
  private val today = LocalDate.of(2026, 12, 30)

  @Test
  fun dayPartsFollowTheStartingHour() {
    val expected =
      mapOf(
        "03:59" to DayPart.NIGHT,
        "04:00" to DayPart.MORNING,
        "10:59" to DayPart.MORNING,
        "11:00" to DayPart.NOON,
        "15:00" to DayPart.AFTERNOON,
        "17:59" to DayPart.AFTERNOON,
        "18:00" to DayPart.NIGHT,
        "00:10" to DayPart.NIGHT,
      )
    assertEquals(expected, expected.mapValues { (time, _) -> dayPart(ms("2026-12-30T$time"), zone) })
  }

  @Test
  fun fullDateShowsTheYearOnlyWhenItDiffers() {
    assertEquals("Rabu 30 Desember, 05.24", formatFullDate(ms("2026-12-30T05:24"), today, zone))
    assertEquals("Minggu 4 Januari 2026, 17.05", formatFullDate(ms("2026-01-04T17:05"), LocalDate.of(2027, 1, 2), zone))
  }

  @Test
  fun rowDateGetsMorePreciseWithAge() {
    assertEquals("Hari ini, 05.24", row("2026-12-30T05:24"))
    assertEquals("Selasa, 17.10", row("2026-12-29T17:10"))
    assertEquals("Senin, 06.00", row("2026-12-21T06:00"))
    assertEquals("Min 20 Des, 06.00", row("2026-12-20T06:00"))
    assertEquals("Sel 30 Des 2025, 06.00", row("2025-12-30T06:00"))
  }

  @Test
  fun weekNamesItsFirstAndLastDay() {
    assertEquals("7 sampai 13 Des", formatWeek(LocalDate.of(2026, 12, 7), today))
    assertEquals("30 Nov sampai 6 Des", formatWeek(LocalDate.of(2026, 11, 30), today))
    assertEquals("29 Des 2025 sampai 4 Jan 2026", formatWeek(LocalDate.of(2025, 12, 29), today))
    assertEquals("8 sampai 14 Des 2025", formatWeek(LocalDate.of(2025, 12, 8), today))
  }

  @Test
  fun calendarWordsAreIndonesian() {
    assertEquals("30 Desember", formatDay(today))
    assertEquals("Desember", formatMonth(today))
    assertEquals(listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"), weekdays)
  }

  @Test
  fun aDateFurtherBackIsNamedByItsPartOfTheMonth() {
    assertEquals("awal Oktober", formatPartOfMonth(LocalDate.of(2026, 10, 10), today))
    assertEquals("pertengahan Oktober", formatPartOfMonth(LocalDate.of(2026, 10, 11), today))
    assertEquals("akhir Oktober", formatPartOfMonth(LocalDate.of(2026, 10, 21), today))
    assertEquals("akhir Desember 2025", formatPartOfMonth(LocalDate.of(2025, 12, 31), today))
  }

  @Test
  fun theDateOfARecordHasTheYearOnlyWhenItDiffers() {
    assertEquals("hari ini", formatRecordDate(ms("2026-12-30T05:24"), today, zone, "hari ini"))
    assertEquals("12 Desember", formatRecordDate(ms("2026-12-12T05:24"), today, zone, "hari ini"))
    assertEquals("12 Des 2025", formatRecordDate(ms("2025-12-12T05:24"), today, zone, "hari ini"))
  }

  @Test
  fun weekStartsOnMonday() {
    assertEquals(LocalDate.of(2026, 12, 28), today.monday())
    assertEquals(LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 28).monday())
    assertEquals(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27).monday())
  }

  private fun row(start: String) = formatRowDate(ms(start), today, zone, todayWord = "Hari ini")

  private fun ms(start: String) = LocalDateTime.parse(start).atZone(zone).toInstant().toEpochMilli()
}
