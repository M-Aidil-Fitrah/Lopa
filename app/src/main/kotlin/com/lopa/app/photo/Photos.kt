package com.lopa.app.photo

import com.lopa.app.data.PhotoDao
import com.lopa.app.data.PhotoEntity
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class Photo(val id: String)

/** The photos that belong to recordings. */
class Photos(
  private val dao: PhotoDao,
  private val files: PhotoFiles,
  private val now: () -> Long = System::currentTimeMillis,
  private val onChange: () -> Unit = {},
) {
  /** Keeps [tidy] away from a file whose row is still to come. */
  private val writing = Mutex()

  val unsentCount: Flow<Int> = dao.unsentCount()

  /** In the order they were added. */
  fun of(recordingId: String): Flow<List<Photo>> =
    dao.of(recordingId).map { all -> all.map { Photo(it.id) } }

  suspend fun add(recordingId: String, jpeg: ByteArray): String {
    val id = UUID.randomUUID().toString()
    keep(PhotoEntity(id, recordingId, now()), jpeg)
    onChange()
    return id
  }

  suspend fun delete(id: String) {
    dao.markDeleted(id, now())
    tidy()
    onChange()
  }

  suspend fun read(id: String): ByteArray? = withContext(Dispatchers.IO) { files.read(id) }

  suspend fun keep(photo: PhotoEntity, jpeg: ByteArray) =
    writing.withLock {
      withContext(Dispatchers.IO) { files.save(photo.id, jpeg) }
      dao.put(photo)
    }

  /** Deletes the files of photos that are gone. */
  suspend fun tidy() =
    writing.withLock {
      val kept = dao.kept().first().toSet()
      withContext(Dispatchers.IO) { (files.all() - kept).forEach(files::delete) }
    }

  /** Deletes the files of photos as they go away, also together with their recording. */
  suspend fun keepTidy() = dao.kept().collect { tidy() }

  suspend fun all(): List<PhotoEntity> = dao.all()

  suspend fun unsent(): List<PhotoEntity> = dao.unsent()

  suspend fun markSent(photo: PhotoEntity) = dao.markSent(photo.id, photo.deletedAtMs != null)

  suspend fun markUnsent(id: String) = dao.markUnsent(id)

  /** Another phone deleted it. */
  suspend fun deletedElsewhere(photo: PhotoEntity, atMs: Long) {
    dao.put(photo.copy(deletedAtMs = atMs, sent = true))
    tidy()
  }
}
