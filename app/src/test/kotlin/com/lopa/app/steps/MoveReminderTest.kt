package com.lopa.app.steps

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class MoveReminderTest {
  private val zone = ZoneOffset.UTC
  private val midnight = LocalDate.of(2026, 12, 30).toEpochDay() * 86_400_000
  private var sitting = Sitting(0, 0)

  /** Returns whether it is time to say something. */
  private fun read(hour: Int, minute: Int, steps: Int): Boolean {
    val (next, remind) = sitting.after(steps, midnight + (hour * 60 + minute) * 60_000L, zone)
    sitting = next
    return remind
  }

  private fun remindersOf(vararg readings: Triple<Int, Int, Int>) =
    readings.filter { (hour, minute, steps) -> read(hour, minute, steps) }.map { it.first to it.second }

  @Test
  fun anHourWithoutWalkingIsEnough() {
    assertEquals(
      listOf(10 to 15),
      remindersOf(
        Triple(9, 0, 300),
        Triple(9, 15, 400),
        Triple(9, 30, 20),
        Triple(9, 45, 0),
        Triple(10, 0, 10),
        Triple(10, 15, 0),
        Triple(10, 30, 0),
      ),
    )
  }

  @Test
  fun aFewStepsAtATimeAddUp() {
    assertEquals(
      emptyList<Any>(),
      remindersOf(Triple(9, 0, 300), Triple(9, 30, 130), Triple(9, 55, 130), Triple(10, 50, 0)),
    )
  }

  /** The night does not count as sitting. */
  @Test
  fun itIsQuietOutsideTheDay() {
    assertEquals(
      listOf(9 to 0),
      remindersOf(Triple(6, 0, 0), Triple(7, 30, 0), Triple(8, 15, 0), Triple(9, 0, 0)),
    )
    sitting = Sitting(0, 0)
    assertEquals(
      listOf(20 to 0),
      remindersOf(Triple(19, 0, 300), Triple(20, 0, 0), Triple(21, 0, 0), Triple(23, 0, 0)),
    )
  }
}
