package com.lopa.app.share

import com.lopa.app.share.Shown.DISTANCE
import com.lopa.app.share.Shown.KILO
import com.lopa.app.share.Shown.PACE
import com.lopa.app.share.Shown.TIME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareChoiceTest {
  @Test
  fun everythingIsShownAtFirst() {
    val choice = ShareChoice()
    assertTrue(Shown.entries.all { it in choice })
  }

  @Test
  fun aFigureCanBeLeftOutAndPutBack() {
    val without = ShareChoice().toggle(PACE)
    assertFalse(PACE in without)
    assertTrue(PACE in without.toggle(PACE))
  }

  @Test
  fun theLastFigureStays() {
    val onlyTime = ShareChoice().toggle(PACE).toggle(DISTANCE)
    assertEquals(onlyTime, onlyTime.toggle(TIME))
    assertFalse(KILO in onlyTime.toggle(KILO))
  }

  @Test
  fun theFirstShownFigureLeads() {
    val all = ShareChoice()
    assertEquals(DISTANCE to listOf(TIME, PACE), all.ranked(DISTANCE, TIME, PACE))
    assertEquals(TIME to listOf(PACE), all.toggle(DISTANCE).ranked(DISTANCE, TIME, PACE))
  }
}
