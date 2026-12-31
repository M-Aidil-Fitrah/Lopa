package com.lopa.app.ui.record

import com.lopa.app.close
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.record.RecordingSession
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import com.lopa.app.training.StepGoal
import com.lopa.app.training.Workout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecordViewModelTest {

  private val dispatcher = StandardTestDispatcher()
  private val db = inMemoryDatabase(dispatcher)
  private val store = RecordingStore(db.recordings())
  private val session = RecordingSession()
  private val started = mutableListOf<Pair<ActivityType, String?>>()

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() {
    db.close()
    Dispatchers.resetMain()
  }

  @Test
  fun interruptedRecordingIsOffered() = viewModelTest {
    val id = interrupted()
    val viewModel = viewModel()
    assertFalse(viewModel.ui.value.loaded)
    runCurrent()

    assertTrue(viewModel.ui.value.loaded)
    assertEquals(id, viewModel.ui.value.unfinished?.id)
    assertEquals(4630.0, viewModel.ui.value.unfinished!!.distanceM, 0.0)
  }

  @Test
  fun recordingInProgressIsNotOfferedAsInterrupted() = viewModelTest {
    interrupted()
    session.publish(RunState(status = RunStatus.RECORDING))
    val viewModel = viewModel()
    runCurrent()
    assertNull(viewModel.ui.value.unfinished)
    assertEquals(RunStatus.RECORDING, viewModel.ui.value.run.status)
  }

  @Test
  fun continuingKeepsTheSameRecording() = viewModelTest {
    val id = interrupted()
    val viewModel = viewModel()
    runCurrent()
    viewModel.continueUnfinished()
    assertEquals(listOf<Pair<ActivityType, String?>>(ActivityType.WALK to id), started)
  }

  @Test
  fun keepingClosesItWithWhatWasSaved() = viewModelTest {
    val id = interrupted()
    val viewModel = viewModel()
    runCurrent()
    viewModel.keepUnfinished()
    runCurrent()

    val kept = store.finished().first().single()
    assertEquals(id, kept.id)
    assertEquals(4630.0, kept.distanceM, 0.0)
    assertEquals(1_500_000, kept.movingMs)
    assertEquals(SAVED_AT, kept.endedAtMs)
    assertNull(viewModel.ui.value.unfinished)
    assertEquals(id, session.justFinished.value)
  }

  @Test
  fun discardingRemovesIt() = viewModelTest {
    interrupted()
    val viewModel = viewModel()
    runCurrent()
    viewModel.discardUnfinished()
    runCurrent()

    assertNull(store.unfinished())
    assertNull(session.justFinished.value)
    assertNull(viewModel.ui.value.unfinished)
    assertTrue(viewModel.ui.value.loaded)
  }

  @Test
  fun startingUsesTheChosenActivity() = viewModelTest {
    val viewModel = viewModel()
    runCurrent()
    viewModel.start(ActivityType.WALK, StepGoal(4_000))
    assertEquals(listOf<Pair<ActivityType, String?>>(ActivityType.WALK to null), started)
    assertEquals(StepGoal(4_000), workout)
  }

  private fun viewModelTest(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

  private fun viewModel() =
    RecordViewModel(store, session) { activity, resumeId, workout ->
      started += activity to resumeId
      this.workout = workout
    }

  private var workout: Workout? = null

  private suspend fun interrupted(): String {
    val before = RecordingStore(db.recordings(), now = { SAVED_AT })
    val id = before.begin(ActivityType.WALK, startedAtMs = 1_000)
    before.save(id, emptyList(), Checkpoint(4630.0, 1_500_000, 0, 900))
    return id
  }

  private companion object {
    const val SAVED_AT = 1_600_000L
  }
}
