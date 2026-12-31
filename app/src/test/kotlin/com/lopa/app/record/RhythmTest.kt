package com.lopa.app.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RhythmTest {

  @Test
  fun aShortWalkHasABarForEveryMinute() {
    val rhythm = rhythmOf("100,110,120,115,60", movingMs = 270_000)!!
    assertEquals(listOf(100, 110, 120, 115, 120), rhythm.bars)
    assertEquals(3, rhythm.fastestMinute)
  }

  @Test
  fun aLongWalkIsPutTogetherIntoFewBars() {
    val minutes = List(37) { if (it in 18..19) 130 else 112 }
    val rhythm = rhythmOf(minutes.joinToString(","), movingMs = 37 * 60_000)!!
    assertEquals(19, rhythm.bars.size)
    assertEquals(130, rhythm.bars[9])
    assertEquals(20, rhythm.fastestMinute)
  }

  /** Half a minute says little about the steps in a whole one. */
  @Test
  fun aLastMinuteThatHardlyBeganDoesNotCount() {
    assertEquals(listOf(100, 110, 120), rhythmOf("100,110,120,20", movingMs = 185_000)!!.bars)
  }

  @Test
  fun aMinuteWithoutStepsAtTheEndIsNotForgotten() {
    assertEquals(listOf(100, 110, 120, 0), rhythmOf("100,110,120", movingMs = 240_000)!!.bars)
  }

  @Test
  fun nothingIsShownForAFewMinutesOrAnOldRecording() {
    assertNull(rhythmOf("100,110", movingMs = 120_000))
    assertNull(rhythmOf(null, movingMs = 1_200_000))
    assertNull(rhythmOf("0,0,0,0", movingMs = 240_000))
    assertNull(rhythmOf("x", movingMs = 240_000))
  }
}
