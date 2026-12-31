package com.lopa.app.progress

import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.ONE_KM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewRecordTest {
  private val day = 86_400_000L

  private fun effort(run: String, distance: RaceDistance, seconds: Long, startDay: Long) =
    Effort(run, distance, seconds * 1000, startDay * day)

  @Test
  fun aRecordOfThisWeekThatBrokeAnOlderOneIsNew() {
    val efforts =
      listOf(
        effort("old", FIVE_KM, 1_581, 10),
        effort("old", ONE_KM, 280, 10),
        effort("new", FIVE_KM, 1_560, 40),
        effort("new", ONE_KM, 286, 40),
      )

    assertEquals(efforts[2], newRecord(efforts, nowMs = 41 * day))
    assertEquals(efforts[2], newRecord(efforts, nowMs = 47 * day))
    assertNull(newRecord(efforts, nowMs = 47 * day + 1))
  }

  @Test
  fun theFirstTimeOverADistanceIsNoNews() {
    assertNull(newRecord(listOf(effort("first", FIVE_KM, 1_581, 40)), nowMs = 41 * day))
  }

  @Test
  fun theLongestDistanceIsTheNews() {
    val efforts =
      listOf(
        effort("old", ONE_KM, 300, 10),
        effort("old", FIVE_KM, 1_700, 10),
        effort("new", ONE_KM, 280, 40),
        effort("new", FIVE_KM, 1_560, 40),
      )

    assertEquals(FIVE_KM, newRecord(efforts, nowMs = 41 * day)!!.distance)
  }
}
