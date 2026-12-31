package com.lopa.app.training

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.progress.TimeGoal
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlanStoreTest {
  private val phone = inMemoryDatabase()
  private var changes = 0
  private val plans = PlanStore(phone.items(), now = { 10 }, onChange = { changes++ })
  private val thursday = LocalDate.of(2026, 12, 31)
  private val goal = TimeGoal(FIVE_KM, 1_500_000)

  @After fun close() = phone.close()

  @Test
  fun thereIsOnePlanUntilItIsStopped() = runBlocking {
    assertNull(plans.plan.first())
    val plan = planFor(goal, emptyList(), emptyList(), thursday, ZoneId.of("UTC"))
    plans.start(plan)
    assertEquals(plan, plans.plan.first())
    plans.stop()
    assertNull(plans.plan.first())
    assertEquals(2, changes)
  }

  /** Days that are already over would count as missed. */
  @Test
  fun aPlanBeginsOnAMonday() {
    fun startOn(today: LocalDate) = planFor(goal, emptyList(), emptyList(), today, ZoneId.of("UTC")).monday
    assertEquals(LocalDate.of(2027, 1, 4), startOn(thursday))
    assertEquals(LocalDate.of(2027, 1, 4), startOn(LocalDate.of(2027, 1, 4)))
  }

  @Test
  fun itStartsFromWhatTheRunnerCanDo() {
    fun run(day: Int, meters: Double) =
      RecordingEntity(
        "$day",
        ActivityType.RUN,
        startedAtMs = LocalDate.of(2026, 10, 1).plusDays(day.toLong()).toEpochDay() * 86_400_000,
        distanceM = meters,
        movingMs = (meters * 330).toLong(),
        updatedAtMs = 0,
      )
    val recordings = listOf(run(80, 6_200.0), run(70, 8_100.0), run(2, 21_000.0))
    val efforts = listOf(Effort("80", FIVE_KM, 1_560_000, 1))
    val plan = planFor(goal, efforts, recordings, thursday, ZoneId.of("UTC"))
    assertEquals(1_560_000, plan.recordMs)
    assertEquals("the long run of October is too long ago", 8_100, plan.longestM)
  }

  @Test
  fun withoutARecordTheGoalIsTheOnlyMeasure() {
    val plan = planFor(goal, emptyList(), emptyList(), thursday, ZoneId.of("UTC"))
    assertEquals(1_650_000, plan.recordMs)
    val faster = listOf(Effort("a", FIVE_KM, 1_400_000, 1))
    assertEquals(1_500_000, planFor(goal, faster, emptyList(), thursday, ZoneId.of("UTC")).recordMs)
  }
}
