package com.lopa.app

import androidx.navigation3.runtime.NavKey
import com.lopa.app.data.RaceDistance
import com.lopa.app.training.Chase
import com.lopa.app.training.Intervals
import kotlinx.serialization.json.Json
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
    assertEquals(listOf(Main, Record()), screens)
  }

  @Test
  fun finishingLeadsToSavingInsteadOfBackToTheRecording() {
    val screens = mutableListOf<NavKey>(Main, Record(Chase(300, 5_000)))
    screens.showSaving("a")
    screens.showSaving("a")
    assertEquals(listOf(Main, save), screens)
  }

  @Test
  fun theStartWidgetOpensANewRecording() {
    screens.answer(Ask.RUN)
    assertEquals(listOf(Main, Record()), screens)
  }

  @Test
  fun theOtherWidgetsOpenTheHomeScreen() {
    screens.answer(Ask.STEPS)
    assertEquals(listOf(Main), screens)
  }

  @Test
  fun aWidgetDoesNotCloseWhatIsNotSavedYet() {
    val saving = mutableListOf<NavKey>(Main, save)
    saving.answer(Ask.RUN)
    assertEquals(listOf(Main, save), saving)
    val new = mutableListOf<NavKey>(ChoosePurpose)
    new.answer(Ask.STEPS)
    assertEquals(listOf(ChoosePurpose), new)
  }

  @Test
  fun aWorkoutStaysOpenWhileItRuns() {
    val workout = Record(Intervals())
    val screens = mutableListOf<NavKey>(Main, workout)
    screens.showRecording()
    assertEquals(listOf(Main, workout), screens)
    assertEquals(workout, Json.decodeFromString<Record>(Json.encodeToString(workout)))
  }

  /** Android can stop the app in the background and open the same screen again. */
  @Test
  fun theGoalScreenKeepsItsDistance() {
    for (key in listOf(EditTimeGoal(RaceDistance.FIVE_KM), EditTimeGoal(null))) {
      assertEquals(key, Json.decodeFromString<EditTimeGoal>(Json.encodeToString(key)))
    }
  }
}
