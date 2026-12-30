package com.lopa.app.record

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The recording as the screens see it. Only the recorder writes to it. */
class RecordingSession {
  private val current = MutableStateFlow(RunState())
  val state: StateFlow<RunState> = current.asStateFlow()

  fun publish(state: RunState) {
    current.value = state
  }

  fun reset() {
    current.value = RunState()
  }
}
