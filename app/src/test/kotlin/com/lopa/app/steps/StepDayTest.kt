package com.lopa.app.steps

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StepDayTest {
  private val zone = ZoneId.of("Asia/Jakarta")
  private val day = LocalDate.of(2026, 12, 30)
  private var days = emptyMap<LocalDate, StepDay>()

  private fun ms(time: LocalDateTime) = time.atZone(zone).toInstant().toEpochMilli()

  private fun read(
    counter: Long,
    hour: Int,
    minute: Int = 0,
    date: LocalDate = day,
    boot: Int = 1,
    bootedAt: LocalDateTime = day.minusDays(3).atStartOfDay(),
    phone: String = "a",
  ) {
    val now = ms(date.atTime(hour, minute))
    days += days.withReading(StepReading(phone, boot, counter, now), ms(bootedAt), 8_000, zone)
  }

  @Test
  fun theFirstReadingOnlySetsTheStart() {
    read(50_000, 9)
    assertEquals(0, days.getValue(day).steps)
    read(50_600, 9, 15)
    assertEquals(600, days.getValue(day).steps)
    assertEquals(600, days.getValue(day).hours[9])
  }

  @Test
  fun stepsAreSharedBetweenTheHoursTheyFellIn() {
    read(1_000, 9, 50)
    read(1_900, 10, 20)
    val today = days.getValue(day)
    assertEquals(300, today.hours[9])
    assertEquals(600, today.hours[10])
    assertEquals(8_000, today.goal)
  }

  @Test
  fun midnightStartsANewDay() {
    read(1_000, 23, 50)
    read(1_200, 0, 10, date = day.plusDays(1))
    assertEquals(100, days.getValue(day).steps)
    assertEquals(100, days.getValue(day.plusDays(1)).steps)
    read(1_250, 0, 25, date = day.plusDays(1))
    assertEquals(150, days.getValue(day.plusDays(1)).steps)
  }

  /** The counter begins at zero again when the phone starts. */
  @Test
  fun aRestartKeepsWhatWasCounted() {
    read(20_000, 9)
    read(20_500, 9, 15)
    read(240, 12, boot = 2, bootedAt = day.atTime(11, 50))
    val today = days.getValue(day)
    assertEquals(740, today.steps)
    assertEquals(500, today.hours[9])
    assertEquals(240, today.hours[11] + today.hours[12])
    // The number of the boot can be missing, the smaller count says the same.
    read(30, 14, boot = 2, bootedAt = day.atTime(13, 55))
    assertEquals(770, days.getValue(day).steps)
  }

  /** Android puts a phone that lies still to sleep and wakes it when it is carried. */
  @Test
  fun afterALongGapTheStepsAreRecentOnes() {
    read(1_000, 1)
    read(1_400, 6)
    val today = days.getValue(day)
    assertEquals(400, today.hours[5])
    assertEquals(400, today.steps)
  }

  @Test
  fun impossibleJumpsAreCut() {
    read(1_000, 9)
    read(900_000, 9, 1)
    assertTrue(days.getValue(day).steps <= 300)
  }

  @Test
  fun aClockThatRunsBackLosesNothing() {
    read(1_000, 9)
    read(1_100, 8, 30)
    assertEquals(100, days.getValue(day).steps)
    read(1_200, 8, 45)
    assertEquals(200, days.getValue(day).steps)
  }

  @Test
  fun anotherPhoneDoesNotContinueTheCount() {
    read(1_000, 9)
    read(90_000, 9, 15, phone = "b")
    assertEquals(0, days.getValue(day).steps)
    read(90_100, 9, 30, phone = "b")
    assertEquals(100, days.getValue(day).steps)
  }

  @Test
  fun activeTimeIsTheTimeOnTheMove() {
    read(1_000, 9)
    read(1_500, 9, 15)
    assertEquals(300, days.getValue(day).activeSec)
    // Running takes more steps in a minute, but a minute has only sixty seconds.
    read(1_500 + 170 * 15, 9, 30)
    assertEquals(300 + 900, days.getValue(day).activeSec)
  }
}
