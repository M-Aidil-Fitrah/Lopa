package com.lopa.app

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {

  private val detail = RecordingDetail("a")
  private val edit = EditRecording("a")
  private val save = SaveRecording("a")
  private val screens = mutableListOf<NavKey>(Main, detail, edit)

  @Test
  fun closingTwiceClosesOneScreen() {
    screens.close(edit)
    screens.close(edit)
    assertEquals(listOf(Main, detail), screens)
  }

  @Test
  fun openingTwiceOpensOneScreen() {
    val screens = mutableListOf<NavKey>(Main)
    screens.open(from = Main, to = detail)
    screens.open(from = Main, to = RecordingDetail("b"))
    assertEquals(listOf(Main, detail), screens)
  }

  @Test
  fun savingLeadsToTheDetailInsteadOfBack() {
    val screens = mutableListOf<NavKey>(Main, save)
    screens.replace(save, detail)
    screens.replace(save, detail)
    assertEquals(listOf(Main, detail), screens)
  }

  @Test
  fun aRunningRecordingComesToTheFrontOnce() {
    screens.showRecording()
    screens.showRecording()
    assertEquals(listOf(Main, Record), screens)
  }

  @Test
  fun finishingLeadsToSavingInsteadOfBackToTheRecording() {
    val screens = mutableListOf<NavKey>(Main, Record)
    screens.showSaving("a")
    screens.showSaving("a")
    assertEquals(listOf(Main, save), screens)
  }
}
