package com.lopa.app.sync

import com.lopa.wire.WireRecording

/** Answers like the real server. */
class FakeServer : SyncServer {
  val kept = mutableMapOf<String, WireRecording>()
  val sent = mutableListOf<WireRecording>()
  var problem: SyncProblem? = null
  var refuses: String? = null
  var whileSending: suspend () -> Unit = {}

  override suspend fun send(recording: WireRecording): Sent {
    problem?.let { throw SyncException(it) }
    sent += recording
    whileSending()
    if (recording.id == refuses) return Sent.REFUSED
    val old = kept[recording.id]
    if (old != null && old.updatedAtMs > recording.updatedAtMs) return Sent.OLDER_THAN_SERVER
    kept[recording.id] = recording
    return Sent.SAVED
  }

  override suspend fun summaries(): List<WireRecording> {
    problem?.let { throw SyncException(it) }
    return kept.values.map { it.copy(points = emptyList(), splits = emptyList()) }
  }

  override suspend fun recording(id: String) = kept[id]
}
