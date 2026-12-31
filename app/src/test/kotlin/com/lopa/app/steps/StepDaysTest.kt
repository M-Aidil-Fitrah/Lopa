package com.lopa.app.steps

import com.lopa.app.data.inMemoryDatabase
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class StepDaysTest {
  private val zone = ZoneId.of("UTC")
  private val phone = inMemoryDatabase()
  private var nights = 0
  private val store = StepDays(phone.items(), zone = { zone }, onChange = { nights++ })
  private val day = LocalDate.of(2026, 12, 30)
  private val midnight = day.toEpochDay() * 86_400_000

  @After fun close() = phone.close()

  private suspend fun read(counter: Long, minutes: Int) =
    store.add(StepReading("a", 1, counter, midnight + minutes * 60_000L), bootedAtMs = 0)

  @Test
  fun readingsAddUpAndSayHowManyAreNew() = runBlocking {
    assertEquals(0, read(500, 600))
    assertEquals(300, read(800, 615))
    assertEquals(200, read(1_000, 630))
    assertEquals(500, store.days.first().getValue(day).steps)
  }

  @Test
  fun theGoalOfADayIsKeptWithIt() = runBlocking {
    read(500, 600)
    assertEquals(8_000, store.days.first().getValue(day).goal)
    store.setGoal(10_000)
    assertEquals(10_000, store.goal.first())
    assertEquals(10_000, store.days.first().getValue(day).goal)
    read(900, 1_440 + 10)
    store.setGoal(6_000)
    val days = store.days.first()
    assertEquals(10_000, days.getValue(day).goal)
    assertEquals(6_000, days.getValue(day.plusDays(1)).goal)
  }

  /** A count that changes all day would always look unsent. */
  @Test
  fun stepsWaitForTheNightToBeSent() = runBlocking {
    read(500, 600)
    read(900, 700)
    assertEquals(0, nights)
    assertEquals(0, phone.items().unsentCount().first())
    read(950, 1_440 + 10)
    assertEquals(1, nights)
    assertEquals(2, phone.items().unsent().size)
  }
}
