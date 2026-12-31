package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.ONE_KM
import com.lopa.app.data.RaceDistance.TEN_KM
import com.lopa.app.data.RecordingEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordsTest {

  private val october = effort("a", FIVE_KM, 28 * 60 + 10, day = 1)
  private val november = effort("b", FIVE_KM, 26 * 60 + 21, day = 40)
  private val december = effort("c", FIVE_KM, 26 * 60, day = 88)

  @Test
  fun theFastestHoldsTheRecord() {
    val slower = effort("d", FIVE_KM, 27 * 60, day = 89)
    val records = recordsOf(listOf(october, november, december, slower, effort("a", ONE_KM, 300, day = 1)))
    assertEquals(december, records[FIVE_KM])
    assertEquals("a", records[ONE_KM]?.recordingId)
    assertEquals(setOf(ONE_KM, FIVE_KM), records.keys)
  }

  /** The screen shows whole seconds, so a new record has to be a whole second faster. */
  @Test
  fun theSameTimeKeepsTheOldRecord() {
    val same = december.copy(recordingId = "e", movingMs = december.movingMs - 0, startedAtMs = day(90))
    val hardlyFaster = same.copy(recordingId = "f", movingMs = december.movingMs + 400)
    assertEquals("c", recordsOf(listOf(december, same, hardlyFaster))[FIVE_KM]?.recordingId)
    val first = december.copy(movingMs = 1_560_900)
    assertEquals("c", recordsOf(listOf(first, same.copy(movingMs = 1_560_100)))[FIVE_KM]?.recordingId)
  }

  @Test
  fun aRunKnowsWhichRecordsItBroke() {
    val efforts =
      listOf(october, november, december, effort("a", ONE_KM, 286, day = 1), effort("c", ONE_KM, 290, day = 88)) +
        effort("c", TEN_KM, 3_300, day = 88)
    assertEquals(
      listOf(HeldRecord(TEN_KM, 3_300_000, null), HeldRecord(FIVE_KM, 1_560_000, beforeMs = 1_581_000)),
      recordsOf(efforts, "c"),
    )
    assertEquals(emptyList<HeldRecord>(), recordsOf(efforts, "b"))
  }

  @Test
  fun aLaterRunIsNotWhatARecordBroke() {
    val efforts = listOf(october, december, effort("z", FIVE_KM, 1_570, day = 89))
    assertEquals(1_690_000L, recordsOf(efforts, "c").single().beforeMs)
  }

  /** The numbers of the design: 8.02 km in 42:43. */
  @Test
  fun aWholeRunTellsWhatIsPossible() {
    val run = run("c", 8_020.0, 42 * 60 + 43, day = 88)
    val estimates = estimates(listOf(effort("c", ONE_KM, 290, day = 88)), listOf(run), day(89))
    assertEquals(25 * 60 + 53L, estimates.getValue(FIVE_KM) / 1000)
    assertEquals(53 * 60 + 58L, estimates.getValue(TEN_KM) / 1000)
  }

  @Test
  fun aFastPartOfARunCountsToo() {
    val run = run("c", 8_020.0, 60 * 60, day = 88)
    val efforts = listOf(effort("c", ONE_KM, 290, day = 88), effort("c", FIVE_KM, 1_560, day = 88))
    assertEquals(1_560L, estimates(efforts, listOf(run), day(89)).getValue(FIVE_KM) / 1000)
  }

  @Test
  fun oldAndShortRunsAndRidesTellNothing() {
    val one = { id: String, day: Int -> effort(id, ONE_KM, 290, day) }
    val none = emptyMap<RaceDistance, Long>()
    assertEquals(none, estimates(emptyList(), emptyList(), day(89)))
    assertEquals(none, estimates(listOf(one("a", 1)), listOf(run("a", 8_000.0, 2_500, day = 1)), day(89)))
    assertEquals(none, estimates(listOf(one("a", 88)), listOf(run("a", 2_900.0, 800, day = 88)), day(89)))
    // A ride has no best efforts at all.
    assertEquals(none, estimates(emptyList(), listOf(run("a", 9_000.0, 900, day = 88)), day(89)))
    val walk = run("a", 8_000.0, 2_500, day = 88).copy(activity = ActivityType.WALK)
    assertEquals(none, estimates(emptyList(), listOf(walk), day(89)))
    val withLongRest = run("a", 8_000.0, 2_500, day = 88).let { it.copy(endedAtMs = it.endedAtMs!! + 900_000) }
    assertEquals(none, estimates(listOf(one("a", 88)), listOf(withLongRest), day(89)))
  }

  private fun day(day: Int) = day * 86_400_000L

  private fun effort(id: String, distance: RaceDistance, seconds: Int, day: Int) =
    Effort(id, distance, seconds * 1000L, day(day))

  private fun run(id: String, meters: Double, seconds: Int, day: Int) =
    RecordingEntity(
      id = id,
      activity = ActivityType.RUN,
      startedAtMs = day(day),
      endedAtMs = day(day) + seconds * 1000L + 87_000,
      distanceM = meters,
      movingMs = seconds * 1000L,
      updatedAtMs = 0,
    )
}
