package com.lopa.app.record

import com.lopa.app.data.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitTrackerTest {

  private val tracker = SplitTracker()

  @Test
  fun splitsMatchTheDesign() {
    tracker.update(1000.0, 340_000)
    tracker.update(2000.0, 672_000)
    tracker.update(3000.0, 993_000)
    tracker.update(4000.0, 1_311_000)
    assertEquals(
      listOf(Split(1, 340_000), Split(2, 332_000), Split(3, 321_000), Split(4, 318_000)),
      tracker.splits,
    )
  }

  @Test
  fun crossingTimeIsBetweenTheTwoPoints() {
    tracker.update(990.0, 330_000)
    tracker.update(1010.0, 336_000)
    assertEquals(listOf(Split(1, 333_000)), tracker.splits)
  }

  @Test
  fun longGapCanFinishSeveralKilometres() {
    tracker.update(500.0, 100_000)
    tracker.update(2500.0, 500_000)
    assertEquals(listOf(Split(1, 200_000), Split(2, 200_000)), tracker.splits)
  }

  @Test
  fun kilometreInProgressMatchesTheDesign() {
    val restored = SplitTracker(listOf(Split(1, 340_000), Split(2, 332_000), Split(3, 321_000)))
    val current = restored.current(3460.0, 1_136_520)
    assertEquals(4, current.km)
    assertEquals(460.0, current.meters, 0.001)
    assertEquals(312, current.paceSecPerKm)
  }

  @Test
  fun paceIsBlankAtTheStartOfAKilometre() {
    tracker.update(1000.0, 340_000)
    assertNull(tracker.current(1049.0, 356_000).paceSecPerKm)
    assertEquals(2, tracker.current(1049.0, 356_000).km)
  }

  @Test
  fun restoredSplitsContinueFromWhereTheyStopped() {
    val restored = SplitTracker(listOf(Split(1, 340_000)))
    restored.update(1500.0, 500_000)
    restored.update(2000.0, 672_000)
    assertEquals(Split(2, 332_000), restored.splits.last())
  }

  @Test
  fun everyKilometreHasItsOwnSteps() {
    tracker.update(1000.0, 700_000, steps = 1_384)
    tracker.update(1500.0, 1_050_000, steps = 2_100)
    tracker.update(2000.0, 1_400_000, steps = 2_760)
    assertEquals(listOf(1_384, 1_376), tracker.splits.map { it.steps })
  }

  /** A kilometre from before the update has no steps, and the one after it cannot know them. */
  @Test
  fun stepsStartOverAfterAKilometreWithoutThem() {
    val restored = SplitTracker(listOf(Split(1, 340_000)))
    restored.update(2000.0, 680_000, steps = 2_700)
    restored.update(3000.0, 1_020_000, steps = 4_050)
    assertEquals(listOf(null, null, 1_350), restored.splits.map { it.steps })
  }

  @Test
  fun timeCutByAutoPauseDoesNotBreakTheNextSplit() {
    tracker.update(990.0, 330_000)
    tracker.update(990.0, 325_000)
    tracker.update(1010.0, 331_000)
    assertEquals(listOf(Split(1, 328_000)), tracker.splits)
  }
}
