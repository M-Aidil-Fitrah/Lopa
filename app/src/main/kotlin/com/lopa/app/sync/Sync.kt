package com.lopa.app.sync

import com.lopa.app.data.ItemDao
import com.lopa.app.data.RecordingDao
import com.lopa.app.photo.Photos
import com.lopa.wire.WireItem
import com.lopa.wire.WirePhoto
import com.lopa.wire.WireRecording
import java.util.Base64

/** Keeps the phone and the server the same. The version that was changed last wins. */
class Sync(
  private val dao: RecordingDao,
  private val items: ItemDao,
  private val photos: Photos,
) {

  /** Sends everything that changed. Returns how many the server refused. */
  suspend fun sendAll(server: SyncServer): Int {
    var refused = 0
    for (recording in dao.unsent()) {
      val id = recording.id
      when (server.send(recording.toWire(dao.points(id), dao.splits(id), dao.laps(id)))) {
        // Marks the version that was sent, so a change made meanwhile still waits its turn.
        Sent.SAVED -> dao.markSent(id, recording.updatedAtMs)
        Sent.OLDER_THAN_SERVER -> server.recording(id)?.let { take(it) }
        Sent.REFUSED -> refused++
      }
    }
    return refused + sendItems(server) + sendPhotos(server)
  }

  private suspend fun sendItems(server: SyncServer): Int {
    var refused = 0
    for (item in items.unsent()) {
      when (server.send(item.toWire())) {
        Sent.SAVED -> items.markSent(item.kind, item.id, item.updatedAtMs)
        Sent.OLDER_THAN_SERVER ->
          server.items().find { it.kind == item.kind && it.id == item.id }?.let { take(it) }
        Sent.REFUSED -> refused++
      }
    }
    return refused
  }

  private suspend fun sendPhotos(server: SyncServer): Int {
    var refused = 0
    for (photo in photos.unsent()) {
      // Without its file there is nothing to send, now or later.
      val wire = photo.toWire(photos.read(photo.id))
      if (wire == null || server.send(wire) != Sent.REFUSED) photos.markSent(photo) else refused++
    }
    return refused
  }

  /**
   * Fetches what is missing or newer on the server. Returns how many recordings came, or got a photo
   * back.
   */
  suspend fun restore(server: SyncServer, onProgress: (done: Int, of: Int) -> Unit = { _, _ -> }): Int {
    val here = dao.versions().associate { it.id to it.updatedAtMs }
    val newer =
      server.summaries().filter {
        val version = here[it.id]
        if (version == null) it.deletedAtMs == null else version < it.updatedAtMs
      }
    val (deleted, wanted) = newer.partition { it.deletedAtMs != null }
    deleted.forEach { take(it) }
    val pictures = missingPhotos(server.photos())
    val of = wanted.size + pictures.size
    var done = 0
    val came = mutableSetOf<String>()
    onProgress(0, of)
    for (summary in wanted) {
      server.recording(summary.id)?.let {
        take(it)
        came += it.id
      }
      onProgress(++done, of)
    }
    for (photo in pictures) {
      server.photo(photo.id)?.let { if (take(it)) came += it.recordingId }
      onProgress(++done, of)
    }
    return came.size
  }

  /** Those that are not here, after deleting what was deleted elsewhere. */
  private suspend fun missingPhotos(there: List<WirePhoto>): List<WirePhoto> {
    val here = photos.all().associateBy { it.id }
    for (photo in there) {
      val deletedAtMs = photo.deletedAtMs ?: continue
      here[photo.id]?.takeIf { it.deletedAtMs == null }?.let { photos.deletedElsewhere(it, deletedAtMs) }
    }
    return there.filter { it.deletedAtMs == null && it.id !in here }
  }

  private suspend fun take(photo: WirePhoto): Boolean {
    val jpeg =
      try {
        photo.jpeg?.let { Base64.getDecoder().decode(it) }
      } catch (_: IllegalArgumentException) {
        null
      }
    if (jpeg != null) photos.keep(photo.toEntity(), jpeg)
    return jpeg != null
  }

  /**
   * Finds what the server lacks, so that [sendAll] sends it again. Goals and other small things
   * that are newer there come along at once. Returns how many recordings the server has that are
   * not here, or not with all of their photos.
   */
  suspend fun compare(server: SyncServer): Int {
    val there = server.summaries().associateBy { it.id }
    val here = dao.versions()
    dao.markUnsent(
      here
        .filter {
          val version = there[it.id]
          if (version == null) it.deletedAtMs == null else version.updatedAtMs < it.updatedAtMs
        }
        .map { it.id }
    )
    compareItems(server)
    val ids = here.map { it.id }.toSet()
    val missing = there.values.filter { it.deletedAtMs == null && it.id !in ids }.map { it.id }
    return (missing + comparePhotos(server)).toSet().size
  }

  /** Returns the recordings whose photos are not all here. */
  private suspend fun comparePhotos(server: SyncServer): List<String> {
    val there = server.photos()
    val missing = missingPhotos(there)
    val known = there.associateBy { it.id }
    photos.all().forEach {
      val photo = known[it.id]
      val lacks = if (photo == null) it.deletedAtMs == null else it.deletedAtMs != null && photo.deletedAtMs == null
      if (lacks) photos.markUnsent(it.id)
    }
    return missing.map { it.recordingId }
  }

  private suspend fun compareItems(server: SyncServer) {
    val there = server.items()
    there.forEach { take(it) }
    val versions = there.associate { (it.kind to it.id) to it.updatedAtMs }
    items.all().forEach {
      val version = versions[it.kind to it.id]
      val lacks = if (version == null) it.body != null else version < it.updatedAtMs
      if (lacks) items.markSent(it.kind, it.id, null)
    }
  }

  private suspend fun take(item: WireItem) = items.replaceOlder(item.toEntity())

  private suspend fun take(recording: WireRecording) =
    dao.replaceOlder(
      recording.toEntity(),
      recording.pointEntities(),
      recording.splitEntities(),
      recording.lapEntities(),
    )
}
