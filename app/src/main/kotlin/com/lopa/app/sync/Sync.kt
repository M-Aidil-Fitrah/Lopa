package com.lopa.app.sync

import com.lopa.app.data.ItemDao
import com.lopa.app.data.RecordingDao
import com.lopa.wire.WireItem
import com.lopa.wire.WireRecording

/** Keeps the phone and the server the same. The version that was changed last wins. */
class Sync(private val dao: RecordingDao, private val items: ItemDao) {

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
    return refused + sendItems(server)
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

  /** Fetches what is missing or newer on the server. Returns how many recordings came. */
  suspend fun restore(server: SyncServer, onProgress: (done: Int, of: Int) -> Unit = { _, _ -> }): Int {
    val here = dao.versions().associate { it.id to it.updatedAtMs }
    val newer =
      server.summaries().filter {
        val version = here[it.id]
        if (version == null) it.deletedAtMs == null else version < it.updatedAtMs
      }
    val (deleted, wanted) = newer.partition { it.deletedAtMs != null }
    deleted.forEach { take(it) }
    onProgress(0, wanted.size)
    var came = 0
    wanted.forEachIndexed { index, summary ->
      server.recording(summary.id)?.let {
        take(it)
        came++
      }
      onProgress(index + 1, wanted.size)
    }
    return came
  }

  /**
   * Finds what the server lacks, so that [sendAll] sends it again. Goals and other small things
   * that are newer there come along at once. Returns how many recordings the server has that are
   * not here.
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
    return there.values.count { it.deletedAtMs == null && it.id !in ids }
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
