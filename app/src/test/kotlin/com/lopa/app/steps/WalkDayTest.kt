package com.lopa.app.steps

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalkDayTest {
  private val zone = ZoneId.of("UTC")
  private val today = LocalDate.of(2026, 12, 30)

  private fun counted(vararg hours: Pair<Int, Int>, goal: Int = 8_000, activeSec: Int = 0) =
    StepDay(List(24) { hour -> hours.toMap()[hour] ?: 0 }, activeSec, goal)

  private fun recording(
    activity: ActivityType,
    date: LocalDate,
    hour: Int,
    minutes: Int,
    meters: Double,
    steps: Int,
  ): RecordingEntity {
    val start = date.toEpochDay() * 86_400_000 + hour * 3_600_000L
    return RecordingEntity(
      "$date$hour",
      activity,
      start,
      endedAtMs = start + minutes * 60_000,
      distanceM = meters,
      movingMs = minutes * 60_000L,
      steps = steps,
      updatedAtMs = 0,
    )
  }

  private fun walkDay(days: Map<LocalDate, StepDay>, recordings: List<RecordingEntity> = emptyList()) =
    walkDay(days, recordings, today, goal = 8_000, zone)

  @Test
  fun distanceComesFromStepsWhereNothingWasRecorded() {
    val run = recording(ActivityType.RUN, today, 5, 40, 7_000.0, 6_000)
    val day = walkDay(mapOf(today to counted(5 to 6_100, 12 to 1_900)), listOf(run))
    assertEquals(8_000, day.steps)
    assertEquals(7_000 + 2_000 * .72, day.distanceM, 1.0)
  }

  @Test
  fun theStrideIsTheOneOfTheWalker() {
    val walks =
      listOf(
        recording(ActivityType.WALK, today.minusDays(3), 17, 50, 4_000.0, 5_000),
        recording(ActivityType.WALK, today.minusDays(4), 17, 5, 90.0, 300),
      )
    val day = walkDay(mapOf(today to counted(12 to 1_000)), walks)
    assertEquals(800.0, day.distanceM, 1.0)
  }

  /** The sensor may still hold back the last steps of a recording. */
  @Test
  fun aDayHasAtLeastTheStepsOfItsRecordings() {
    val walk = recording(ActivityType.WALK, today, 17, 30, 2_400.0, 3_200)
    assertEquals(3_200, walkDay(mapOf(today to counted(17 to 3_000)), listOf(walk)).steps)
    assertEquals(3_200, walkDay(emptyMap(), listOf(walk)).steps)
  }

  @Test
  fun theStreakGoesOnUntilTheDayIsOver() {
    val full = counted(12 to 8_000)
    val before = (1L..4L).associate { today.minusDays(it) to full }
    assertEquals(4, walkDay(before + (today to counted(9 to 100))).streak)
    assertEquals(5, walkDay(before + (today to full)).streak)
    assertEquals(2, walkDay(before + (today.minusDays(3) to counted(9 to 7_999))).streak)
    assertEquals(0, walkDay(emptyMap()).streak)
  }

  private fun streakOf(vararg reached: Int): Streak? {
    val days = (0..80).associate { today.minusDays(it.toLong()) to counted(9 to if (it in reached) 8_000 else 100) }
    return streakOn(today, days, emptyList(), 8_000, zone)
  }

  @Test
  fun aStreakKnowsSinceWhenItIsTheLongest() {
    val five = (0..4).toList()
    assertEquals(Streak(5, null, 5), streakOf(*five.toIntArray()))
    // Seven days that ended 40 days ago, on the 20th of November.
    val seven = (40..46).toList()
    assertEquals(Streak(5, LocalDate.of(2026, 11, 20), 7), streakOf(*(five + seven).toIntArray()))
    // Three days between do not make it shorter.
    assertEquals(Streak(5, LocalDate.of(2026, 11, 20), 7), streakOf(*(five + (10..12) + seven).toIntArray()))
  }

  @Test
  fun aDayUnderTheGoalHasNoStreak() {
    assertNull(streakOf(1, 2, 3))
  }

  @Test
  fun theStreakNowIsNotOverBeforeTheDayIs() {
    fun now(vararg reached: Int): Pair<Int, Int> {
      val days = (0..80).associate { today.minusDays(it.toLong()) to counted(9 to if (it in reached) 8_000 else 100) }
      return streakNow(today, days, emptyList(), 8_000, zone).let { it.days to it.best }
    }
    assertEquals(3 to 3, now(0, 1, 2))
    assertEquals(2 to 2, now(1, 2))
    assertEquals(0 to 4, now(5, 6, 7, 8))
    assertEquals(1 to 4, now(0, 5, 6, 7, 8))
    assertEquals(0 to 0, now())
    assertEquals(0, streakNow(today, emptyMap(), emptyList(), 8_000, zone).days)
  }

  @Test
  fun aDayIsMeasuredByTheGoalItHad() {
    val easy = counted(12 to 5_000, goal = 5_000)
    assertEquals(1, walkDay(mapOf(today.minusDays(1) to easy)).streak)
  }

  @Test
  fun hoursKnowWhichStepsWereRun() {
    val run = recording(ActivityType.RUN, today, 5, 90, 12_000.0, 12_000)
    val day =
      walkDay(mapOf(today to counted(5 to 8_100, 6 to 4_500, 12 to 900)), listOf(run))
    assertEquals(HourSteps(5, 8_100, 8_000), day.hours[5])
    assertEquals(HourSteps(6, 4_500, 4_000), day.hours[6])
    assertEquals(HourSteps(12, 900, 0), day.hours[12])
    assertEquals(12_000, day.runSteps)
    assertEquals(run, day.run)
    assertNull(walkDay(mapOf(today to counted(9 to 10))).run)
  }

  @Test
  fun theWeekRunsFromMondayToSunday() {
    val day = walkDay(mapOf(today to counted(9 to 9_300), today.minusDays(1) to counted(9 to 500)))
    assertEquals(LocalDate.of(2026, 12, 28), day.week.first().first)
    assertEquals(listOf(0, 500, 9_300, 0, 0, 0, 0), day.week.map { it.second })
  }
}
