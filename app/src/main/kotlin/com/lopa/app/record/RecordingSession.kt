package com.lopa.app.record

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The recording as the screens see it. */
class RecordingSession {
  private val current = MutableStateFlow(RunState())
  val state: StateFlow<RunState> = current.asStateFlow()

  fun publish(state: RunState) {
    current.value = state
  }

  private val finished = MutableStateFlow<String?>(null)

  /** The recording that was just finished and still waits for its name. */
  val justFinished: StateFlow<String?> = finished.asStateFlow()

  fun finished(id: String) {
    finished.value = id
  }

  /** Call once the save screen is open, so it does not open twice. */
  fun saveScreenOpened() {
    finished.value = null
  }

  fun reset() {
    current.value = RunState()
  }
}
