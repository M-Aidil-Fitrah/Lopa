package com.lopa.app.history

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryTest {

  private val zone = ZoneId.of("Asia/Jakarta")
  private val today = LocalDate.of(2026, 12, 30)

  private val recordings =
    listOf(
      recording("a", "2026-12-30T05:24", 8_020.0),
      recording("b", "2026-12-29T17:10", 3_100.0, ActivityType.WALK),
      recording("c", "2026-12-29T05:30", 1_000.0),
      recording("d", "2026-12-27T06:00", 12_000.0),
      recording("e", "2026-11-30T23:50", 5_000.0),
    )

  @Test
  fun monthCountsOnlyThisMonth() {
    val history = historyOf(recordings, only = null, today, zone)
    assertEquals(24_120.0, history.monthDistanceM, 0.001)
    assertEquals(4, history.monthCount)
  }

  @Test
  fun weeksStartOnMondayNewestFirst() {
    val weeks = historyOf(recordings, only = null, today, zone).weeks
    assertEquals(listOf("2026-12-28", "2026-12-21", "2026-11-30"), weeks.map { it.monday.toString() })
    assertEquals(listOf("a", "b", "c"), weeks[0].recordings.map { it.id })
    assertEquals(12_120.0, weeks[0].distanceM, 0.001)
  }

  @Test
  fun filterAppliesToEverything() {
    val history = historyOf(recordings, only = ActivityType.WALK, today, zone)
    assertEquals(3_100.0, history.monthDistanceM, 0.001)
    assertEquals(1, history.monthCount)
    assertEquals(listOf("b"), history.weeks.flatMap { it.recordings }.map { it.id })
    assertEquals(1, history.days.count { it.activity != null })
  }

  @Test
  fun calendarHasEveryDayOfTheMonth() {
    val days = historyOf(recordings, only = null, today, zone).days
    assertEquals(31, days.size)
    assertEquals(LocalDate.of(2026, 12, 1), days.first().date)
    assertNull(days[0].activity)
    assertEquals(0f, days[0].share, 0f)
  }

  @Test
  fun aDayAddsUpAndTakesTheLongerKind() {
    val day = historyOf(recordings, only = null, today, zone).days[28]
    assertEquals(4_100.0, day.distanceM, 0.001)
    assertEquals(ActivityType.WALK, day.activity)
  }

  @Test
  fun longestDayIsTheBiggest() {
    val days = historyOf(recordings, only = null, today, zone).days
    assertEquals(1f, days[26].share, 0f)
    assertTrue(days[28].share < days[29].share)
  }

  @Test
  fun aLonelyShortWalkIsNotTheBiggest() {
    val short = listOf(recording("a", "2026-12-30T05:24", 500.0))
    assertTrue(historyOf(short, only = null, today, zone).days[29].share < 0.2f)
  }

  @Test
  fun nothingRecordedYet() {
    val history = historyOf(emptyList(), only = null, today, zone)
    assertEquals(0, history.monthCount)
    assertEquals(31, history.days.size)
    assertEquals(emptyList<HistoryWeek>(), history.weeks)
  }

  private fun recording(
    id: String,
    start: String,
    distanceM: Double,
    activity: ActivityType = ActivityType.RUN,
  ): RecordingEntity {
    val ms = LocalDateTime.parse(start).atZone(zone).toInstant().toEpochMilli()
    return RecordingEntity(id, activity, ms, ms + 1, distanceM, updatedAtMs = ms)
  }
}
