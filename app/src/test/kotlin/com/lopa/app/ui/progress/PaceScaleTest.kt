package com.lopa.app.ui.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceScaleTest {
  @Test
  fun theFastestIsOnTopAndTheSlowestAtTheBottom() {
    val scale = paceScale(listOf(358, 340, 326))

    assertEquals(0f, scale.down(326), 0f)
    assertEquals(1f, scale.down(358), 0f)
    assertEquals(.5f, scale.down(342), .001f)
  }

  @Test
  fun marksTheRoundPacesNearBothEnds() {
    assertEquals(listOf(330, 350), paceScale(listOf(358, 340, 326)).marks)
    assertEquals(listOf(300, 360), paceScale(listOf(290, 380)).marks)
  }

  @Test
  fun aSmallDifferenceDoesNotLookLikeAMountain() {
    val scale = paceScale(listOf(330, 332))

    assertEquals(.45f, scale.down(330), .001f)
    assertEquals(.55f, scale.down(332), .001f)
  }

  @Test
  fun onePointLiesInTheMiddle() {
    assertEquals(.5f, paceScale(listOf(330)).down(330), .001f)
  }

  @Test
  fun everyScaleHasOneOrTwoMarksInside() {
    for (fastest in 200..500 step 3) {
      for (range in 0..240 step 7) {
        val scale = paceScale(listOf(fastest, fastest + range))

        assertTrue("$fastest+$range ${scale.marks}", scale.marks.size in 1..2)
        assertTrue("$fastest+$range", scale.marks.all { scale.down(it) in 0f..1f })
      }
    }
  }
}
