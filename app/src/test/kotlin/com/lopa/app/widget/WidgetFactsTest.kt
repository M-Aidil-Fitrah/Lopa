package com.lopa.app.widget

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.progress.WeekGoal
import com.lopa.app.steps.StepDay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetFactsTest {

  private val today = LocalDate.of(2026, 12, 30)

  @Test
  fun theWeekHasItsLanesAndItsGoal() {
    val facts =
      facts(
        recordings = listOf(run("a", 28, 5_400.0), walk("b", 29, 3_000.0), run("c", 30, 8_000.0)),
        weekGoal = WeekGoal(runM = 20_000, walkM = 6_000, movingMs = null),
      )
    assertEquals(13_400.0, facts.distanceM, .01)
    assertEquals(20_000, facts.goalM)
    assertEquals(.67f, facts.lanes[0], .001f)
    assertEquals(.5f, facts.lanes[1], .001f)
    assertEquals(3 / 7f, facts.lanes[3], .001f)
    assertEquals(3, facts.activeDays)
  }

  @Test
  fun someoneWhoWalksSeesTheWalksFirst() {
    val facts =
      facts(
        recordings = listOf(run("a", 28, 5_000.0), walk("b", 29, 3_000.0)),
        weekGoal = WeekGoal(runM = 20_000, walkM = 6_000, movingMs = null),
        activity = ActivityType.WALK,
      )
    assertEquals(3_000.0, facts.distanceM, .01)
    assertEquals(6_000, facts.goalM)
    assertEquals(.5f, facts.lanes[0], .001f)
    assertEquals(.25f, facts.lanes[1], .001f)
  }

  @Test
  fun theStreakAndTheStepsComeFromTheCounter() {
    val days =
      (27..30).associate { LocalDate.of(2026, 12, it) to StepDay(List(24) { 400 }, 0, 9_000) }
    val facts = facts(days = days)
    assertEquals(4, facts.streak)
    assertEquals(9_600, facts.steps)
    assertEquals(9_000, facts.stepGoal)
  }

  @Test
  fun aPhoneWithoutACounterShowsNoSteps() {
    val facts = facts(days = null)
    assertNull(facts.steps)
    assertEquals(0, facts.streak)
  }

  private fun facts(
    recordings: List<RecordingEntity> = emptyList(),
    weekGoal: WeekGoal = WeekGoal(),
    days: Map<LocalDate, StepDay>? = emptyMap(),
    activity: ActivityType = ActivityType.RUN,
  ) = widgetFacts(recordings, weekGoal, days, 9_000, activity, today, ZoneOffset.UTC)

  private fun run(id: String, day: Int, metres: Double) = recording(id, ActivityType.RUN, day, metres)

  private fun walk(id: String, day: Int, metres: Double) =
    recording(id, ActivityType.WALK, day, metres)

  private fun recording(id: String, activity: ActivityType, day: Int, metres: Double): RecordingEntity {
    val startedAtMs =
      LocalDateTime.of(2026, 12, day, 6, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    return RecordingEntity(
      id = id,
      activity = activity,
      startedAtMs = startedAtMs,
      endedAtMs = startedAtMs + 1_800_000,
      distanceM = metres,
      movingMs = 1_800_000,
      updatedAtMs = startedAtMs,
    )
  }
}
