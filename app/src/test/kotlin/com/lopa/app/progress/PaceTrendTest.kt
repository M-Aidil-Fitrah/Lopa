package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceTrendTest {
  private val jakarta = ZoneId.of("Asia/Jakarta")
  private val today = LocalDate.of(2026, 12, 30)

  @Test
  fun aWeekIsAllItsRunsTogether() {
    val trend = trend(run("2026-12-28", 5.0, 360), run("2026-12-30", 15.0, 320), walk("2026-12-29", 4.0, 700))
    val point = trend.points.single()
    assertEquals(LocalDate.of(2026, 12, 28), point.from)
    assertEquals(330, point.secPerKm)
    assertEquals(1f, point.at)
    assertTrue(trend.isCurrent)
  }

  @Test
  fun eightWeeksEndWithThisOne() {
    val trend = trend(run("2026-11-08", 5.0, 400), run("2026-11-09", 5.0, 358), run("2026-12-25", 5.0, 330))
    assertEquals(listOf(358, 330), trend.points.map { it.secPerKm })
    assertEquals(LocalDate.of(2026, 11, 9), trend.points.first().from)
    assertEquals(0f, trend.points.first().at)
    assertEquals(6f / 7, trend.points.last().at, 1e-6f)
    assertFalse(trend.isCurrent)
    assertEquals(28, trend.gainSec)
  }

  @Test
  fun sixMonthsHaveWeeksAndAYearHasMonths() {
    val runs = arrayOf(run("2026-01-05", 5.0, 420), run("2026-07-06", 5.0, 380), run("2026-07-20", 5.0, 370), run("2026-12-30", 5.0, 330))
    val half = trend(*runs, span = TrendSpan.SIX_MONTHS)
    assertEquals(listOf(380, 370, 330), half.points.map { it.secPerKm })
    assertEquals(0f, half.points.first().at)
    val year = trend(*runs, span = TrendSpan.YEAR)
    assertEquals(listOf(420, 375, 330), year.points.map { it.secPerKm })
    assertEquals(LocalDate.of(2026, 7, 1), year.points[1].from)
    assertEquals(6f / 11, year.points[1].at, 1e-6f)
  }

  @Test
  fun aRunOfAFewStepsHasNoPace() {
    assertEquals(0, trend(run("2026-12-30", .02, 330)).points.size)
    assertEquals(0, trend().gainSec)
  }

  private fun trend(vararg runs: RecordingEntity, span: TrendSpan = TrendSpan.EIGHT_WEEKS) =
    paceTrend(runs.toList(), span, today, jakarta)

  private fun walk(date: String, km: Double, pace: Int) = run(date, km, pace).copy(activity = ActivityType.WALK)

  private fun run(date: String, km: Double, pace: Int) =
    RecordingEntity(
      id = "$date-$km",
      activity = ActivityType.RUN,
      startedAtMs = LocalDate.parse(date).atTime(6, 0).atZone(jakarta).toInstant().toEpochMilli(),
      distanceM = km * 1000,
      movingMs = (km * pace * 1000).toLong(),
      updatedAtMs = 0,
    )
}
