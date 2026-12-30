package com.lopa.app.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.RecordingStore
import com.lopa.app.record.RecordingSession
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecordUiState(
  val loaded: Boolean = false,
  val run: RunState = RunState(),
  val unfinished: RecordingEntity? = null,
)

class RecordViewModel(
  private val store: RecordingStore,
  private val session: RecordingSession,
  private val startRecording: (ActivityType, String?) -> Unit,
) : ViewModel() {
  private class Interrupted(val recording: RecordingEntity?)

  private val interrupted = MutableStateFlow<Interrupted?>(null)

  val ui: StateFlow<RecordUiState> =
    combine(session.state, interrupted) { run, interrupted ->
        RecordUiState(loaded = interrupted != null, run = run, unfinished = interrupted?.recording)
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, RecordUiState())

  init {
    viewModelScope.launch {
      session.state
        .map { it.status == RunStatus.IDLE }
        .distinctUntilChanged()
        .collect { idle -> if (idle) lookForInterrupted() else interrupted.value = Interrupted(null) }
    }
  }

  fun start(activity: ActivityType) = startRecording(activity, null)

  fun continueUnfinished() {
    val recording = ui.value.unfinished ?: return
    startRecording(recording.activity, recording.id)
  }

  fun keepUnfinished() = settle { recording ->
    val saved =
      Checkpoint(
        recording.distanceM,
        recording.movingMs,
        recording.pointCount,
        recording.longestGapMs,
      )
    store.finish(recording.id, endedAtMs = recording.updatedAtMs, saved)
  }

  fun discardUnfinished() = settle { recording -> store.discard(recording.id) }

  private fun settle(action: suspend (RecordingEntity) -> Unit) {
    val recording = ui.value.unfinished ?: return
    viewModelScope.launch {
      action(recording)
      lookForInterrupted()
    }
  }

  private suspend fun lookForInterrupted() {
    interrupted.value = Interrupted(store.unfinished())
  }
}
