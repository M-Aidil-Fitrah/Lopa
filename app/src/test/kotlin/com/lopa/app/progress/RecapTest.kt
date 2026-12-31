package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecapTest {
  private val zone = ZoneId.of("Asia/Jakarta")

  private fun recording(year: Int, month: Int, day: Int, km: Double, activity: ActivityType = ActivityType.RUN): RecordingEntity {
    val startedAtMs = LocalDateTime.of(year, month, day, 0, 10).atZone(zone).toInstant().toEpochMilli()
    return RecordingEntity("$startedAtMs", activity, startedAtMs, startedAtMs + 1, km * 1000, (km * 360_000).toLong(), updatedAtMs = 0)
  }

  private val all =
    listOf(
      recording(2026, 12, 31, 5.0),
      recording(2026, 7, 9, 12.0),
      recording(2026, 7, 2, 8.0, ActivityType.WALK),
      recording(2026, 7, 1, 10.0),
      recording(2026, 1, 1, 6.0),
      recording(2025, 12, 31, 42.0),
    )

  @Test
  fun aYearIsAddedUp() {
    val recap = recapOf(all, 2026, zone)
    assertEquals(ActivityType.RUN, recap.main)
    assertEquals(33_000.0, recap.distanceM, .1)
    assertEquals(4, recap.times)
    assertEquals(33 * 360_000L, recap.movingMs)
    assertEquals(8_000.0, recap.walkM, .1)
    assertEquals(12, recap.months.size)
    assertEquals(22_000.0, recap.months[6], .1)
    assertEquals(0.0, recap.months[1], .1)
    assertEquals(Month.JULY, recap.best)
  }

  @Test
  fun aYearOfOnlyWalking() {
    val walks = listOf(recording(2026, 3, 1, 4.0, ActivityType.WALK), recording(2026, 3, 2, 5.0, ActivityType.WALK))
    val recap = recapOf(walks, 2026, zone)
    assertEquals(ActivityType.WALK, recap.main)
    assertEquals(9_000.0, recap.distanceM, .1)
    assertEquals(2, recap.times)
    assertEquals(Month.MARCH, recap.best)
  }

  @Test
  fun aYearWithoutAnything() {
    val recap = recapOf(emptyList(), 2026, zone)
    assertEquals(0, recap.times)
    assertNull(recap.best)
  }

  @Test
  fun yearsThatHaveSomething() {
    assertEquals(listOf(2025, 2026), yearsOf(all, zone))
    assertEquals(emptyList<Int>(), yearsOf(emptyList(), zone))
  }
}
