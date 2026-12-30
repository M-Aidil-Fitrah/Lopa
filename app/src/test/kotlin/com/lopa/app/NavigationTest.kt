package com.lopa.app

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {

  private val detail = RecordingDetail("a")
  private val edit = EditRecording("a")
  private val screens = mutableListOf<NavKey>(Record, Recordings, detail, edit)

  @Test
  fun closingTwiceClosesOneScreen() {
    screens.close(edit)
    screens.close(edit)
    assertEquals(listOf(Record, Recordings, detail), screens)
  }

  @Test
  fun openingTwiceOpensOneScreen() {
    val screens = mutableListOf<NavKey>(Record, Recordings)
    screens.open(from = Recordings, to = detail)
    screens.open(from = Recordings, to = RecordingDetail("b"))
    assertEquals(listOf(Record, Recordings, detail), screens)
  }

  @Test
  fun savingLeadsToTheDetailInsteadOfBack() {
    val save = SaveRecording("a")
    val screens = mutableListOf<NavKey>(Record, save)
    screens.replace(save, detail)
    screens.replace(save, detail)
    assertEquals(listOf(Record, detail), screens)
  }
}
