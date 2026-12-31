package com.lopa.app.imports

import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.sync.FakePreferences
import java.io.File
import java.io.FileNotFoundException
import java.nio.channels.FileChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImportCenterTest {
  @get:Rule val folder = TemporaryFolder()
  private val database = inMemoryDatabase()
  private val preferences = FakePreferences()
  private var scheduled = 0
  private var cancelled = 0
  private var changes = 0
  private val released = mutableListOf<String>()

  @After fun close() = database.close()

  private fun center(open: (String) -> FileChannel = { FileChannel.open(File(it).toPath()) }) =
    ImportCenter(
      Importer(database.recordings()),
      preferences,
      open = open,
      schedule = { scheduled++ },
      cancel = { cancelled++ },
      release = { released += it },
      onChange = { changes++ },
    )

  private suspend fun count() = RecordingStore(database.recordings()).finished().first().size

  private fun file(vararg files: Pair<String, ByteArray>): String =
    folder.newFile().apply { writeBytes(zip(*files)) }.path

  private fun day(day: Int) = START_MS + day * 86_400_000L

  /** One run a day, like years of running. */
  private fun strava(days: Int, seconds: Int = 300): String {
    val rows = (1..days).joinToString("\n") { """$it,"Dec 1, 2026",Lari $it,Run,,activities/$it.gpx.gz""" }
    val more = "\n900,x,Gowes,Ride,,activities/900.gpx.gz\n901,x,Tangan,Run,,"
    return file(
      *(1..days).map { "activities/$it.gpx.gz" to gzip(gpx(seconds = seconds, startMs = day(it))) }.toTypedArray(),
      "activities/900.gpx.gz" to gzip(gpx(type = "cycling")),
      "activities.csv" to (rows + more).encodeToByteArray(),
    )
  }

  @Test
  fun anArchiveComesInWhole() = runBlocking {
    val center = center()
    val path = strava(5)
    center.beginArchive(path)
    assertEquals(1, scheduled)
    assertFalse(center.archive.value!!.isDone)
    center.runArchive()
    val done = center.archive.value!!
    assertTrue(done.isDone)
    assertEquals(5, done.of)
    assertEquals(5, done.done)
    assertEquals(5, done.added)
    assertEquals(1, done.otherSports)
    assertEquals(1, done.withoutFile)
    assertEquals(5, count())
    assertEquals(1, changes)
    assertEquals(listOf(path), released)
  }

  /** What stage twelve promises: hundreds of runs, stopped, gone on with, and imported twice. */
  @Test
  fun hundredsOfRunsStoppedAndGoneOnWith() = runBlocking {
    val path = strava(300)
    val first = center()
    first.beginArchive(path)
    val job = launch(Dispatchers.Default) { first.runArchive() }
    first.archive.first { it!!.done >= 40 }
    first.stopArchive()
    job.join()
    assertEquals(1, cancelled)
    assertTrue(first.archive.value!!.stopped)
    val before = first.archive.value!!.done
    assertTrue(before in 40..299)

    // The app was closed meanwhile.
    val second = center()
    assertEquals(before, second.archive.value!!.done)
    second.resume()
    assertEquals(1, scheduled)
    second.continueArchive()
    second.resume()
    assertEquals(3, scheduled)
    assertFalse(second.archive.value!!.stopped)
    second.runArchive()
    val done = second.archive.value!!
    assertEquals(300, done.done)
    assertEquals(300, done.added + done.known)
    assertTrue(done.known <= 1)
    assertEquals(300, count())

    second.beginArchive(path)
    second.runArchive()
    assertEquals(0, second.archive.value!!.added)
    assertEquals(300, second.archive.value!!.known)
    assertEquals(300, count())
  }

  @Test
  fun aBrokenFileDoesNotStopTheOthers() = runBlocking {
    val center = center()
    center.beginArchive(file("1.gpx" to gpx(), "2.gpx" to "rusak".encodeToByteArray(), "3.gpx" to gpx(startMs = day(1))))
    center.runArchive()
    val done = center.archive.value!!
    assertEquals(3, done.done)
    assertEquals(2, done.added)
    assertEquals(1, done.broken)
  }

  @Test
  fun whatIsWrongWithAnArchiveIsSaid() = runBlocking {
    val gone = center { throw FileNotFoundException() }
    gone.beginArchive("x")
    gone.runArchive()
    assertEquals(ArchiveProblem.GONE, gone.archive.value!!.problem)

    val center = center()
    center.beginArchive(folder.newFile().apply { writeText("halo") }.path)
    center.runArchive()
    assertEquals(ArchiveProblem.NOT_AN_ARCHIVE, center.archive.value!!.problem)

    center.beginArchive(file("foto.jpg" to ByteArray(3)))
    center.runArchive()
    assertEquals(ArchiveProblem.NO_RUNS, center.archive.value!!.problem)
    // There is no use in trying again by itself.
    val before = scheduled
    center().resume()
    assertEquals(before, scheduled)
  }

  @Test
  fun nothingRunsWithoutAnArchive() = runBlocking {
    center().runArchive()
    assertEquals(0, changes)
  }

  @Test
  fun filesThatWerePicked() = runBlocking {
    val center = center()
    val path = { bytes: ByteArray -> folder.newFile().apply { writeBytes(bytes) }.path }
    center.addFiles(listOf(path(gpx()), path(gpx()), path(gpx(startMs = day(1))), path("halo".encodeToByteArray()), "/tidak/ada"))
    val files = center.files.value!!
    assertFalse(files.isBusy)
    assertEquals(mapOf(Arrival.ADDED to 2, Arrival.KNOWN to 1, Arrival.BROKEN to 2), files.arrived)
    assertEquals(2, count())
    assertEquals(1, changes)
    assertNull(center.archive.value)
    center.forgetFiles()
    assertNull(center.files.value)
  }

  /** Somebody may pick the archive with the button for files. */
  @Test
  fun aPickedArchiveIsTakenAsOne() = runBlocking {
    val center = center()
    val path = strava(2)
    center.addFiles(listOf(path))
    assertNull(center.files.value)
    assertEquals(path, center.archive.value!!.from)
    assertEquals(1, scheduled)
  }
}
