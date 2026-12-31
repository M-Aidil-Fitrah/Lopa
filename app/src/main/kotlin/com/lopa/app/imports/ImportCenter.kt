package com.lopa.app.imports

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.BufferedInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Files that were picked one by one, and what became of the runs in them. */
data class PickedFiles(val isBusy: Boolean, val arrived: Map<Arrival, Int> = emptyMap())

enum class ArchiveProblem {
  /** The file was moved or deleted. */
  GONE,
  NOT_AN_ARCHIVE,
  NO_RUNS,
}

/** How far an archive has come. [of] is null until its list has been read. */
@Serializable
data class ArchiveProgress(
  val from: String,
  val of: Int? = null,
  val done: Int = 0,
  val added: Int = 0,
  val known: Int = 0,
  val otherSports: Int = 0,
  val withoutFile: Int = 0,
  val broken: Int = 0,
  val stopped: Boolean = false,
  val problem: ArchiveProblem? = null,
) {
  val isDone: Boolean
    get() = of != null && done >= of
}

/** Everything that comes in from other apps and watches. */
class ImportCenter(
  private val importer: Importer,
  private val kept: SharedPreferences,
  private val open: (place: String) -> FileChannel,
  /** Asks the phone to call [runArchive], also when the app is closed. */
  private val schedule: () -> Unit,
  private val cancel: () -> Unit,
  /** Keeps the right to read an archive for as long as it is needed. */
  private val hold: (place: String) -> Unit = {},
  private val release: (place: String) -> Unit = {},
  private val onChange: () -> Unit = {},
) {
  private val oneAtATime = Mutex()

  private val currentFiles = MutableStateFlow<PickedFiles?>(null)
  val files: StateFlow<PickedFiles?> = currentFiles.asStateFlow()

  private val currentArchive = MutableStateFlow(remembered())
  val archive: StateFlow<ArchiveProgress?> = currentArchive.asStateFlow()

  /** Adds single files. An archive among them goes its own way. */
  suspend fun addFiles(places: List<String>) {
    if (currentFiles.value?.isBusy == true) return
    currentFiles.value = PickedFiles(isBusy = true)
    val arrived = mutableListOf<Arrival>()
    var archives = 0
    for (place in places) {
      try {
        withContext(Dispatchers.IO) { open(place) }.use { file ->
          val stream = BufferedInputStream(Channels.newInputStream(file))
          if (stream.isZip()) {
            archives++
            beginArchive(place)
          } else {
            arrived += importer.add(stream, bringBack = true)
          }
        }
      } catch (_: IOException) {
        arrived += Arrival.BROKEN
      }
      currentFiles.value = PickedFiles(isBusy = true, arrived.counted())
    }
    currentFiles.value = PickedFiles(isBusy = false, arrived.counted()).takeIf { arrived.isNotEmpty() || archives == 0 }
    if (Arrival.ADDED in arrived) onChange()
  }

  /** What became of older files says nothing about now. */
  fun forgetFiles() {
    if (currentFiles.value?.isBusy == false) currentFiles.value = null
  }

  fun beginArchive(place: String) {
    archive.value?.from?.let { if (it != place) release(it) }
    hold(place)
    update { ArchiveProgress(place) }
    schedule()
  }

  fun stopArchive() {
    update { it?.copy(stopped = !it.isDone) }
    cancel()
  }

  fun continueArchive() {
    update { it?.copy(stopped = false, problem = null) }
    schedule()
  }

  /** Call when the app opens, because some phones forget what was scheduled. */
  fun resume() {
    archive.value?.let { if (!it.isDone && !it.stopped && it.problem == null) schedule() }
  }

  /** Goes on where it was, until the end or until this is cancelled. */
  suspend fun runArchive() =
    oneAtATime.withLock {
      val start = archive.value
      if (start == null || start.isDone || start.stopped) return@withLock
      val addedBefore = start.added
      try {
        withContext(Dispatchers.IO) { open(start.from).use { read(ZipIndex(it), start) } }
      } catch (_: NotAZipException) {
        fail(start, ArchiveProblem.NOT_AN_ARCHIVE)
      } catch (_: FileNotFoundException) {
        fail(start, ArchiveProblem.GONE)
      } catch (_: SecurityException) {
        // The phone took back the right to read it.
        fail(start, ArchiveProblem.GONE)
      } catch (_: IOException) {
        fail(start, ArchiveProblem.NOT_AN_ARCHIVE)
      } finally {
        withContext(NonCancellable) {
          val now = archive.value
          if (now?.from == start.from) {
            if (now.isDone) release(now.from)
            if (now.added > addedBefore) onChange()
          }
        }
      }
    }

  private suspend fun read(zip: ZipIndex, start: ArchiveProgress) {
    val archive = archiveOf(zip)
    if (archive.runs.isEmpty()) return fail(start, ArchiveProblem.NO_RUNS)
    if (start.of != archive.runs.size) {
      step(start.from) {
        it.copy(of = archive.runs.size, done = 0, otherSports = archive.otherSports, withoutFile = archive.withoutFile)
      }
    }
    for (index in (this.archive.value?.done ?: 0) until archive.runs.size) {
      currentCoroutineContext().ensureActive()
      if (this.archive.value?.takeIf { it.from == start.from }?.stopped != false) return
      val run = archive.runs[index]
      val arrived =
        try {
          zip.open(run.entry).use { importer.add(it, run.name, run.sport) }
        } catch (_: IOException) {
          listOf(Arrival.BROKEN)
        }
      // Written down after every run, because the phone may close the app at any moment.
      step(start.from) { it.after(arrived) }
    }
  }

  private fun ArchiveProgress.after(arrived: List<Arrival>): ArchiveProgress {
    val counts = arrived.counted()
    fun of(arrival: Arrival) = counts[arrival] ?: 0
    return copy(
      done = done + 1,
      added = added + of(Arrival.ADDED),
      known = known + of(Arrival.KNOWN),
      otherSports = otherSports + of(Arrival.OTHER_SPORT),
      broken = broken + of(Arrival.BROKEN) + of(Arrival.EMPTY),
    )
  }

  private fun fail(start: ArchiveProgress, problem: ArchiveProblem) = step(start.from) { it.copy(problem = problem) }

  /** Does nothing once another archive was picked. */
  private fun step(place: String, change: (ArchiveProgress) -> ArchiveProgress) {
    update { if (it?.from == place) change(it) else it }
  }

  /** The runner may stop it at the same moment as a run arrives. */
  @Synchronized
  private fun update(change: (ArchiveProgress?) -> ArchiveProgress?) {
    val progress = change(archive.value)
    currentArchive.value = progress
    kept.edit {
      if (progress == null) remove(ARCHIVE) else putString(ARCHIVE, Json.encodeToString(progress))
    }
  }

  private fun remembered(): ArchiveProgress? =
    try {
      kept.getString(ARCHIVE, null)?.let { Json.decodeFromString<ArchiveProgress>(it) }
    } catch (_: SerializationException) {
      null
    }

  private companion object {
    const val ARCHIVE = "archive"
  }
}

private fun List<Arrival>.counted() = groupingBy { it }.eachCount()

private fun BufferedInputStream.isZip(): Boolean {
  mark(2)
  val found = read() == 'P'.code && read() == 'K'.code
  reset()
  return found
}
