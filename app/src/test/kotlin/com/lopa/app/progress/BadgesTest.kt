package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BadgesTest {
  private val zone = ZoneId.of("Asia/Jakarta")

  private fun at(month: Int, day: Int, hour: Int = 6, minute: Int = 0) =
    LocalDateTime.of(2026, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

  private fun recording(startedAtMs: Long, km: Double, activity: ActivityType = ActivityType.RUN) =
    RecordingEntity("$startedAtMs", activity, startedAtMs, startedAtMs + 1, km * 1000, (km * 330_000).toLong(), updatedAtMs = 0)

  private fun badges(
    recordings: List<RecordingEntity>,
    efforts: List<Effort> = emptyList(),
    goals: List<TimeGoal> = emptyList(),
  ) = badgesOf(recordings, efforts, goals, zone)

  @Test
  fun everythingIsAheadAtFirst() {
    val all = badges(emptyList())
    assertTrue(all.isNotEmpty())
    assertTrue(all.all { it.earnedAtMs == null })
    assertTrue(all.none { it is Badge.Best })
  }

  @Test
  fun theFirstTimeOverADistance() {
    val efforts =
      listOf(
        Effort("a", RaceDistance.FIVE_KM, 1_700_000, at(10, 12)),
        Effort("b", RaceDistance.FIVE_KM, 1_600_000, at(11, 9)),
        Effort("b", RaceDistance.TEN_KM, 3_400_000, at(11, 9)),
      )
    val runs = listOf(recording(at(11, 9), 12.0), recording(at(10, 12), 5.2))
    val first = badges(runs, efforts).filterIsInstance<Badge.First>()
    assertEquals(at(10, 12), first.single { it.distance == RaceDistance.FIVE_KM }.earnedAtMs)
    assertEquals(at(11, 9), first.single { it.distance == RaceDistance.TEN_KM }.earnedAtMs)
    val half = first.single { it.distance == RaceDistance.HALF_MARATHON }
    assertNull(half.earnedAtMs)
    assertEquals(12_000.0, half.farthestM, .1)
  }

  @Test
  fun aRunWithoutATrackCountsAsWell() {
    val first = badges(listOf(recording(at(3, 1), 10.1))).filterIsInstance<Badge.First>()
    assertEquals(listOf(at(3, 1), at(3, 1), null), first.sortedBy { it.distance }.map { it.earnedAtMs })
  }

  @Test
  fun theFastestIsTheRecord() {
    val efforts =
      listOf(
        Effort("a", RaceDistance.FIVE_KM, 1_700_000, at(10, 12)),
        Effort("b", RaceDistance.FIVE_KM, 1_560_000, at(12, 30)),
      )
    val best = badges(emptyList(), efforts).filterIsInstance<Badge.Best>().single()
    assertEquals(Badge.Best(RaceDistance.FIVE_KM, 1_560_000, at(12, 30)), best)
  }

  @Test
  fun fiveRunsBeforeHalfPastFive() {
    val early = (1..4).map { recording(at(12, it, 5, 29), 3.0) }
    val late = recording(at(12, 5, 5, 30), 3.0)
    val walk = recording(at(12, 6, 5, 0), 3.0, ActivityType.WALK)
    val before = badges(early + late + walk).filterIsInstance<Badge.Early>().single()
    assertEquals(Badge.Early(4, null), before)
    val more = early + recording(at(12, 9, 4, 0), 3.0) + recording(at(12, 8, 5, 0), 3.0)
    val after = badges(more).filterIsInstance<Badge.Early>().single()
    assertEquals(Badge.Early(6, at(12, 8, 5, 0)), after)
  }

  @Test
  fun aHundredKilometresInOneMonth() {
    val almost = (1..9).map { recording(at(7, it), 9.9) } + recording(at(8, 1), 20.0)
    val ahead = badges(almost).filterIsInstance<Badge.BigMonth>().single()
    assertNull(ahead.earnedAtMs)
    assertEquals(89_100.0, ahead.bestM, .1)
    val done = badges(almost + recording(at(7, 28), 11.0) + recording(at(7, 30), 5.0))
    assertEquals(at(7, 28), done.filterIsInstance<Badge.BigMonth>().single().earnedAtMs)
  }

  @Test
  fun aGoalIsABadgeOnceItIsReached() {
    val goal = TimeGoal(RaceDistance.FIVE_KM, 1_500_000)
    val slow = Effort("a", RaceDistance.FIVE_KM, 1_560_000, at(10, 1))
    val ahead = badges(emptyList(), listOf(slow), listOf(goal)).filterIsInstance<Badge.Under>().single()
    assertEquals(Badge.Under(goal, 60_000, null), ahead)
    val reached = Effort("b", RaceDistance.FIVE_KM, 1_499_000, at(11, 1))
    val faster = Effort("c", RaceDistance.FIVE_KM, 1_450_000, at(12, 1))
    val done = badges(emptyList(), listOf(slow, reached, faster), listOf(goal))
    assertEquals(Badge.Under(goal, 0, at(11, 1)), done.filterIsInstance<Badge.Under>().single())
    val never = badges(emptyList(), goals = listOf(goal)).filterIsInstance<Badge.Under>().single()
    assertNull(never.leftMs)
  }

  @Test
  fun aLongWalkCountsAsWell() {
    val walks = listOf(recording(at(9, 2), 10.4, ActivityType.WALK), recording(at(9, 1), 10.0, ActivityType.WALK))
    assertEquals(at(9, 1), badges(walks).filterIsInstance<Badge.FirstWalk>().single().earnedAtMs)
    val run = listOf(recording(at(9, 1), 12.0))
    assertEquals(Badge.FirstWalk(0.0, null), badges(run).filterIsInstance<Badge.FirstWalk>().single())
  }

  @Test
  fun whatWasEarnedComesFirst() {
    val all = badges(emptyList(), listOf(Effort("a", RaceDistance.TEN_KM, 3_400_000, at(11, 9))))
    val earned = all.map { it.earnedAtMs != null }
    assertEquals(earned.sortedDescending(), earned)
    assertTrue(earned.first())
  }

  @Test
  fun someAreAlmostThere() {
    val goal = TimeGoal(RaceDistance.FIVE_KM, 1_500_000)
    assertTrue(Badge.Under(goal, 60_000, null).isNear)
    assertFalse(Badge.Under(goal, 200_000, null).isNear)
    assertFalse(Badge.Under(goal, null, null).isNear)
    assertFalse(Badge.Under(goal, 0, 5).isNear)
    assertTrue(Badge.BigMonth(89_000.0, null).isNear)
    assertFalse(Badge.BigMonth(40_000.0, null).isNear)
    assertTrue(Badge.Early(4, null).isNear)
    assertFalse(Badge.First(RaceDistance.TEN_KM, 5_000.0, null).isNear)
  }
}
