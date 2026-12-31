package com.lopa.app.backup

import android.content.SharedPreferences
import androidx.core.content.edit
import com.lopa.app.data.RecordingDao
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

enum class BackupProblem {
  /** The folder was moved or deleted, or may not be opened any more. */
  NO_FOLDER,
  /** Such as when the phone is full. */
  NOT_WRITTEN,
  /** There is nothing of Lopa in the folder. */
  NO_BACKUP,
}

/** The folder with the backup, and how it went the last time. */
@Serializable
data class BackupStatus(
  val folder: String? = null,
  val lastSavedAtMs: Long? = null,
  val bytes: Long = 0,
  /** How many recordings are in the folder but not here. */
  val canRestore: Int = 0,
  val problem: BackupProblem? = null,
)

/** What is going on, and what came of the last thing that was asked for by hand. */
data class BackupWork(
  val doing: Doing? = null,
  val done: Int = 0,
  val of: Int = 0,
  val restored: Int? = null,
  val exported: Int? = null,
  val problem: BackupProblem? = null,
) {
  enum class Doing {
    SAVING,
    RESTORING,
    EXPORTING,
  }
}

/** Everything about the backup in a folder. Without a folder, nothing here does anything. */
class BackupCenter(
  private val backup: Backup,
  private val recordings: RecordingDao,
  private val kept: SharedPreferences,
  private val open: (folder: String) -> BackupFolder,
  /** Asks the phone to call [save] soon, also when the app is closed. */
  private val schedule: () -> Unit,
  private val onRestored: () -> Unit = {},
  private val now: () -> Long = System::currentTimeMillis,
) {
  private val oneAtATime = Mutex()

  private val currentStatus = MutableStateFlow(remembered())
  val status: StateFlow<BackupStatus> = currentStatus.asStateFlow()

  private val currentWork = MutableStateFlow(BackupWork())
  val work: StateFlow<BackupWork> = currentWork.asStateFlow()

  /** How many recordings changed since the last backup. */
  @OptIn(ExperimentalCoroutinesApi::class)
  val waiting: Flow<Int> =
    status.map { it.lastSavedAtMs ?: 0 }.flatMapLatest { recordings.changedSince(it) }

  /** Call when something is new, changed or deleted. */
  fun changed() {
    if (status.value.folder != null) schedule()
  }

  fun use(folder: String) {
    if (folder != status.value.folder) keep(BackupStatus(folder))
    schedule()
  }

  /** Call when the app opens, because some phones forget what was scheduled. */
  suspend fun saveWaiting() {
    if (status.value.folder != null && waiting.first() > 0) schedule()
  }

  suspend fun save() {
    val place = status.value.folder ?: return
    working(BackupWork.Doing.SAVING) { onProgress ->
      val startedAtMs = now()
      val problem = trying { folder(place) { backup.save(it, onProgress) } }
      // Another folder may have been picked meanwhile.
      if (status.value.folder != place) return@working BackupWork()
      if (problem == null) {
        val folder = withContext(Dispatchers.IO) { open(place) }
        val bytes = withContext(Dispatchers.IO) { folder.list().values.sum() }
        keep(BackupStatus(place, startedAtMs, bytes, backup.missing(folder)))
      } else {
        keep(status.value.copy(problem = problem))
      }
      BackupWork()
    }
  }

  /** A folder with a backup in it is also used for the next ones, unless there is one already. */
  suspend fun restore(place: String) =
    working(BackupWork.Doing.RESTORING) { onProgress ->
      var restored = 0
      var found = false
      val problem =
        trying {
          folder(place) {
            found = backup.isIn(it)
            restored = backup.restore(it, onProgress)
          }
        }
      if (restored > 0) onRestored()
      if (problem != null) return@working BackupWork(problem = problem)
      if (!found) return@working BackupWork(problem = BackupProblem.NO_BACKUP)
      if (status.value.folder == null) use(place)
      if (status.value.folder == place) keep(status.value.copy(canRestore = 0))
      BackupWork(restored = restored)
    }

  /** [write] puts all recordings into a file and returns how many there were. */
  suspend fun export(write: suspend (onProgress: (done: Int, of: Int) -> Unit) -> Int) =
    working(BackupWork.Doing.EXPORTING) { onProgress ->
      var exported = 0
      val problem = trying { exported = write(onProgress) }
      if (problem == null) BackupWork(exported = exported) else BackupWork(problem = BackupProblem.NOT_WRITTEN)
    }

  /** The result of something that was asked for before says nothing about now. */
  fun forgetResult() {
    if (currentWork.value.doing == null) currentWork.value = BackupWork()
  }

  private suspend fun working(
    doing: BackupWork.Doing,
    block: suspend (onProgress: (done: Int, of: Int) -> Unit) -> BackupWork,
  ) =
    oneAtATime.withLock {
      var result = BackupWork()
      try {
        currentWork.value = BackupWork(doing)
        result = block { done, of -> currentWork.value = BackupWork(doing, done, of) }
      } finally {
        currentWork.value = result
      }
    }

  private class NoFolder(cause: Throwable) : IOException(cause)

  private suspend fun folder(place: String, use: suspend (BackupFolder) -> Unit) {
    val folder =
      try {
        withContext(Dispatchers.IO) { open(place) }
      } catch (gone: IOException) {
        throw NoFolder(gone)
      }
    use(folder)
  }

  private suspend fun trying(block: suspend () -> Unit): BackupProblem? =
    try {
      block()
      null
    } catch (_: NoFolder) {
      BackupProblem.NO_FOLDER
    } catch (_: IOException) {
      BackupProblem.NOT_WRITTEN
    }

  private fun keep(status: BackupStatus) {
    currentStatus.value = status
    kept.edit { putString(STATUS, Json.encodeToString(status)) }
  }

  private fun remembered(): BackupStatus =
    try {
      kept.getString(STATUS, null)?.let { Json.decodeFromString<BackupStatus>(it) }
    } catch (_: SerializationException) {
      null
    } ?: BackupStatus()

  private companion object {
    const val STATUS = "status"
  }
}
