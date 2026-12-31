package com.lopa.app.training

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.ONE_KM
import com.lopa.app.data.RecordingEntity
import com.lopa.app.progress.TimeGoal
import org.junit.Assert.assertEquals
import org.junit.Test

class PaceChoicesTest {
  private val goals = listOf(TimeGoal(ONE_KM, 270_000), TimeGoal(FIVE_KM, 1_500_000))
  private val efforts =
    listOf(Effort("a", ONE_KM, 290_000, 1), Effort("a", FIVE_KM, 1_560_000, 1), Effort("b", FIVE_KM, 1_600_000, 2))

  private fun recording(id: String, activity: ActivityType, meters: Double, ms: Long) =
    RecordingEntity(id, activity, startedAtMs = 0, distanceM = meters, movingMs = ms, updatedAtMs = 0)

  private val recordings =
    listOf(
      recording("d", ActivityType.WALK, 3_000.0, 2_000_000),
      recording("c", ActivityType.RUN, 120.0, 90_000),
      recording("b", ActivityType.RUN, 8_020.0, 2_566_000),
    )

  @Test
  fun goalRecordAndLastRunComeWithTheirPace() {
    val choices = paceChoices(5_000, goals, efforts, recordings)
    assertEquals(listOf(300, 312, 319), choices.map { it.paceSecPerKm })
    assertEquals("a", choices[1].record?.recordingId)
    assertEquals("b", choices[2].run?.id)
  }

  @Test
  fun aDistanceWithoutAGoalTakesTheNearestOne() {
    assertEquals(FIVE_KM, paceChoices(3_000, goals, efforts, recordings).first().goal?.distance)
    assertEquals(FIVE_KM, paceChoices(10_000, goals, efforts, recordings).first().goal?.distance)
    assertEquals(ONE_KM, paceChoices(1_000, goals, efforts, recordings).first().goal?.distance)
  }

  @Test
  fun aNewRunnerHasNoChoices() {
    assertEquals(emptyList<PaceChoice>(), paceChoices(5_000, emptyList(), emptyList(), emptyList()))
  }
}
