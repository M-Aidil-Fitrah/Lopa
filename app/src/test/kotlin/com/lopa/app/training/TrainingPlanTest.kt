package com.lopa.app.training

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.training.SessionKind.EASY
import com.lopa.app.training.SessionKind.INTERVALS
import com.lopa.app.training.SessionKind.LONG
import com.lopa.app.training.SessionKind.RACE
import com.lopa.app.training.SessionKind.REST
import com.lopa.app.training.SessionKind.TEMPO
import com.lopa.app.training.SessionKind.WALK
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingPlanTest {
  private val zone = ZoneId.of("Asia/Jakarta")
  private val monday = LocalDate.of(2026, 12, 14)
  private val plan = TrainingPlan(RaceDistance.FIVE_KM, 1_500_000, 1_560_000, monday.toEpochDay(), 8_000)

  private fun recording(date: LocalDate, meters: Double, activity: ActivityType = ActivityType.RUN) =
    RecordingEntity(
      id = "$date-$activity",
      activity = activity,
      startedAtMs = date.atTime(5, 30).atZone(zone).toInstant().toEpochMilli(),
      endedAtMs = 1,
      distanceM = meters,
      movingMs = (meters * 330).toLong(),
      updatedAtMs = 0,
    )

  private fun week(today: LocalDate, vararg recordings: RecordingEntity) =
    planWeek(plan, recordings.toList(), today, zone)

  @Test
  fun theWeekFollowsTheDesign() {
    assertEquals(listOf(EASY, WALK, LONG, REST, INTERVALS, WALK, TEMPO), plan.sessions(3).map { it.kind })
  }

  @Test
  fun weeksAreCountedFromTheStart() {
    assertEquals(1, plan.weekOn(monday))
    assertEquals(3, plan.weekOn(LocalDate.of(2027, 1, 1)))
    assertEquals(8, plan.weekOn(monday.plusDays(55)))
    assertNull("over", plan.weekOn(monday.plusDays(56)))
    assertNull("not yet", plan.weekOn(monday.minusDays(1)))
  }

  /** The paces go from the record towards the goal, week by week. */
  @Test
  fun pacesComeFromTheRecordAndTheGoal() {
    val third = plan.sessions(3)
    assertEquals(285, third[4].paceSecPerKm)
    assertEquals(325, third[6].paceSecPerKm)
    assertTrue(third[0].paceSecPerKm!! > third[6].paceSecPerKm!!)
    assertEquals(300, plan.sessions(8)[6].paceSecPerKm)
  }

  @Test
  fun theLastWeekIsLightAndEndsWithTheRace() {
    val last = plan.sessions(8)
    assertEquals(RACE, last[6].kind)
    assertEquals(Chase(300, 5_000), last[6].workout)
    assertTrue(last.none { it.kind == LONG || it.kind == TEMPO })
    assertTrue(last.sumOf { it.distanceM } < plan.sessions(7).sumOf { it.distanceM } * .75)
  }

  @Test
  fun theLongRunNeverGrowsMoreThanATenth() {
    RaceDistance.entries.forEach { distance ->
      val plan = plan.copy(distance = distance, goalMs = (distance.meters * 330).toLong(), recordMs = (distance.meters * 350).toLong(), longestM = 5_000)
      val longs = (1..7).map { week -> plan.sessions(week).first { it.kind == LONG }.distanceM }
      (1..6).forEach { assertTrue("$distance $longs", longs[it] <= longs.take(it).max() * 1.12 + 500) }
      assertTrue("$distance starts from what the runner can do: $longs", longs.first() <= 6_500)
      assertTrue("$distance has a lighter week", longs[3] < longs[2])
    }
  }

  @Test
  fun aRecordingOfTheDayCompletesTheSession() {
    val days = week(monday.plusDays(16), recording(monday.plusDays(14), 5_400.0), recording(monday.plusDays(15), 3_100.0, ActivityType.WALK))
    assertEquals(3, days.first().week)
    assertEquals(listOf(DayStatus.DONE, DayStatus.DONE, DayStatus.TODAY, DayStatus.AHEAD), days.take(4).map { it.status })
    assertEquals(5_400.0, days[0].recording!!.distanceM, 0.0)
    assertEquals(DayStatus.AHEAD, days[4].status)
  }

  @Test
  fun aShortJogDoesNotCompleteALongRun() {
    val days = week(monday.plusDays(16), recording(monday.plusDays(16), 2_000.0))
    assertEquals(DayStatus.TODAY, days[2].status)
  }

  /** Wednesday was missed, so everything hard moves, and the last hard session falls off. */
  @Test
  fun aMissedHardDayMovesOnWithoutPilingUp() {
    val days = week(monday.plusDays(17))
    assertEquals(DayStatus.MISSED, days[2].status)
    assertEquals(listOf(LONG, REST, INTERVALS, REST), days.drop(3).map { it.session.kind }.map { if (it == WALK) REST else it })
    assertTrue(days.map { it.session.isHard && it.status != DayStatus.MISSED }.zipWithNext().none { (a, b) -> a && b })
  }

  @Test
  fun aMissedWalkStaysMissed() {
    val days = week(monday.plusDays(16))
    assertEquals(DayStatus.MISSED, days[1].status)
    assertEquals(LONG, days[2].session.kind)
  }

  /** A rest day cannot be missed. */
  @Test
  fun aPastRestDayIsDone() {
    val days = week(monday.plusDays(18), recording(monday.plusDays(16), 8_000.0))
    assertEquals(REST, days[3].session.kind)
    assertEquals(DayStatus.DONE, days[3].status)
    assertEquals(INTERVALS, days[4].session.kind)
    assertEquals(DayStatus.TODAY, days[4].status)
  }

  @Test
  fun theNextSessionSkipsWhatIsDoneAndResting() {
    val done = recording(monday.plusDays(16), 8_000.0)
    assertEquals(INTERVALS, nextSession(plan, listOf(done), monday.plusDays(16), zone)?.session?.kind)
    assertEquals(EASY, nextSession(plan, listOf(recording(monday.plusDays(20), 9_000.0)), monday.plusDays(20), zone)?.session?.kind)
    assertNull(nextSession(plan, emptyList(), monday.plusDays(60), zone))
  }

  @Test
  fun hardSessionsOfTheWeekAreCounted() {
    val days = week(monday.plusDays(18), recording(monday.plusDays(16), 8_000.0))
    assertEquals(1 to 3, hardDone(days))
  }
}
