package com.lopa.app.sync

import com.lopa.wire.WireItem
import com.lopa.wire.WirePhoto
import com.lopa.wire.WireRecording

/** Answers like the real server. */
class FakeServer : SyncServer {
  val kept = mutableMapOf<String, WireRecording>()
  val sent = mutableListOf<WireRecording>()
  val items = mutableMapOf<Pair<String, String>, WireItem>()
  val photos = mutableMapOf<String, WirePhoto>()
  var photosSent = 0
  var losesPhotos = false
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

  override suspend fun send(item: WireItem): Sent {
    problem?.let { throw SyncException(it) }
    if (item.id == refuses) return Sent.REFUSED
    val old = items[item.kind to item.id]
    if (old != null && old.updatedAtMs > item.updatedAtMs) return Sent.OLDER_THAN_SERVER
    items[item.kind to item.id] = item
    return Sent.SAVED
  }

  override suspend fun items(): List<WireItem> {
    problem?.let { throw SyncException(it) }
    return items.values.toList()
  }

  override suspend fun send(photo: WirePhoto): Sent {
    problem?.let { throw SyncException(it) }
    photosSent++
    photos[photo.id] = photo
    return Sent.SAVED
  }

  override suspend fun photos(): List<WirePhoto> {
    problem?.let { throw SyncException(it) }
    return photos.values.map { it.copy(jpeg = null) }
  }

  override suspend fun photo(id: String) = photos[id].takeIf { !losesPhotos }
}
