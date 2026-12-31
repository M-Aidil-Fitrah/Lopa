package com.lopa.app.history

import com.lopa.app.data.ActivityType
import com.lopa.app.data.ActivityType.RUN
import com.lopa.app.data.ActivityType.WALK
import com.lopa.app.data.RecordingEntity
import com.lopa.app.progress.WeekGoal
import java.time.LocalDate
import java.time.ZoneOffset.UTC
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeekGoalTest {
  private val wednesday = LocalDate.of(2026, 12, 30)

  private fun recording(day: Int, km: Double, minutes: Long, activity: ActivityType = RUN) =
    RecordingEntity(
      id = "$day-$km",
      activity = activity,
      startedAtMs = wednesday.withDayOfMonth(day).atTime(5, 30).toInstant(UTC).toEpochMilli(),
      distanceM = km * 1000,
      movingMs = minutes * 60_000,
      updatedAtMs = 0,
    )

  private val recordings =
    listOf(
      recording(30, 8.0, 45),
      recording(29, 3.0, 30, WALK),
      recording(22, 40.0, 240),
      recording(21, 9.0, 90, WALK),
    )

  private fun week(goal: WeekGoal) = weekOf(recordings, wednesday, UTC, goal)

  @Test
  fun aLaneIsFullAtItsGoalWhateverLastWeekWas() {
    val week = week(WeekGoal(runM = 20_000, walkM = 6_000, movingMs = 150 * 60_000))

    assertEquals(.4f, week.fill(RUN), .001f)
    assertEquals(.5f, week.fill(WALK), .001f)
    assertEquals(.5f, week.timeFill, .001f)
  }

  @Test
  fun aSmallGoalIsNotStretched() {
    assertEquals(1f, week(WeekGoal(walkM = 2_000)).fill(WALK), 0f)
  }

  @Test
  fun theFlagStandsAtTheGoal() {
    assertEquals(20_000.0, week(WeekGoal(runM = 20_000)).flagM(RUN)!!, 0.0)
  }

  @Test
  fun aLaneWithoutAGoalStillFollowsLastWeek() {
    val week = week(WeekGoal(runM = 20_000))

    assertEquals(9_000.0, week.flagM(WALK)!!, .001)
    assertEquals(3f / 9, week.fill(WALK), .001f)
    assertEquals(75f / 330, week.timeFill, .001f)
  }

  @Test
  fun tellsWhichLanesHaveAGoal() {
    val week = week(WeekGoal(runM = 20_000))

    assertEquals(20_000, week.goalM(RUN))
    assertNull(week.goalM(WALK))
  }
}
