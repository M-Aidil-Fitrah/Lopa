package com.lopa.app.progress

import com.lopa.app.data.Effort
import com.lopa.app.data.ItemEntity
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.TEN_KM
import com.lopa.app.data.inMemoryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalsTest {

  private var now = 10L
  private var changes = 0
  private val phone = inMemoryDatabase()
  private val goals = GoalStore(phone.items(), now = { now++ }, onChange = { changes++ })
  private val five = TimeGoal(FIVE_KM, 1_500_000)

  @After fun close() = phone.close()

  @Test
  fun thereIsOneTimeGoalForEveryDistance() = runBlocking {
    goals.set(five)
    goals.set(TimeGoal(TEN_KM, 3_000_000))
    goals.set(five.copy(movingMs = 1_440_000))
    assertEquals(listOf(five.copy(movingMs = 1_440_000), TimeGoal(TEN_KM, 3_000_000)), goals.times.first())
    goals.remove(TimeGoal(TEN_KM, 3_000_000))
    assertEquals(listOf(FIVE_KM), goals.times.first().map { it.distance })
    assertEquals(4, changes)
  }

  @Test
  fun theWeekStartsWithoutAGoal() = runBlocking {
    assertEquals(WeekGoal(), goals.week.first())
    goals.set(WeekGoal(runM = 20_000, walkM = 6_000, movingMs = 9_000_000))
    assertEquals(WeekGoal(20_000, 6_000, 9_000_000), goals.week.first())
    goals.set(WeekGoal(runM = 25_000))
    assertEquals(WeekGoal(runM = 25_000), goals.week.first())
    goals.set(WeekGoal())
    assertEquals(WeekGoal(), goals.week.first())
  }

  /** A newer version of the app can know distances that this one does not. */
  @Test
  fun aGoalThatCannotBeReadIsLeftAlone() = runBlocking {
    phone.items().put(ItemEntity("time-goal", "MARATHON", """{"distance":"MARATHON","movingMs":1}""", 5))
    goals.set(five)
    assertEquals(listOf(five), goals.times.first())
    assertEquals(2, phone.items().all().size)
  }

  @Test
  fun progressGoesFromTheFirstTimeToTheGoal() {
    val efforts = listOf(effort("a", 1_690, 1), effort("b", 1_560, 2), effort("c", 1_650, 3))
    val progress = progressOf(five, efforts)
    assertEquals("a", progress.first?.recordingId)
    assertEquals("b", progress.record?.recordingId)
    assertEquals(60_000L, progress.leftMs)
    assertEquals(.68f, progress.share, .005f)
    assertFalse(progress.reached)
  }

  @Test
  fun aGoalIsReachedInWholeSeconds() {
    val progress = progressOf(five, listOf(effort("a", 1_690, 1), effort("b", 1_500, 2).copy(movingMs = 1_500_800)))
    assertTrue(progress.reached)
    assertEquals(1f, progress.share)
    assertEquals(0L, progress.leftMs)
  }

  @Test
  fun aGoalWithoutARunHasNoProgress() {
    val progress = progressOf(five, listOf(Effort("a", TEN_KM, 3_000_000, 1)))
    assertNull(progress.first)
    assertNull(progress.leftMs)
    assertEquals(0f, progress.share)
    assertFalse(progress.reached)
    val once = progressOf(five, listOf(effort("a", 1_690, 1)))
    assertEquals(0f, once.share)
    assertEquals(190_000L, once.leftMs)
    // The first run was already fast enough.
    assertEquals(1f, progressOf(five, listOf(effort("a", 1_400, 1))).share)
  }

  private fun effort(id: String, seconds: Int, startedAtMs: Long) = Effort(id, FIVE_KM, seconds * 1000L, startedAtMs)
}
