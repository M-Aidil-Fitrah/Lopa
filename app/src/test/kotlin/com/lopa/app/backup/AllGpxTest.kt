package com.lopa.app.backup

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.imports.ImportCenter
import com.lopa.app.imports.Importer
import com.lopa.app.imports.START_MS
import com.lopa.app.imports.gpx
import com.lopa.app.sync.FakePreferences
import java.io.File
import java.nio.channels.FileChannel
import java.time.ZoneId
import java.util.zip.ZipFile
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AllGpxTest {
  @get:Rule val folder = TemporaryFolder()

  private fun import(path: String, importer: Importer) = runBlocking {
    val center = ImportCenter(importer, FakePreferences(), { FileChannel.open(File(it).toPath()) }, {}, {})
    center.beginArchive(path)
    center.runArchive()
    center.archive.value!!
  }

  /** What stage twelve promises: all runs in one file that other apps, and Lopa, can read. */
  @Test
  fun everythingGoesOutAndComesInAgain() = runBlocking {
    val database = inMemoryDatabase()
    val importer = Importer(database.recordings())
    importer.add(gpx(seconds = 600, name = "Lari pagi").inputStream())
    importer.add(gpx(seconds = 900, name = "Lari pagi", startMs = START_MS + 20_000_000, metersPerSecond = 1.4, type = "walking").inputStream())
    importer.add(gpx(seconds = 600, name = "", startMs = START_MS + 86_400_000).inputStream())
    val store = RecordingStore(database.recordings())
    val all = store.finished().first()

    val file = folder.newFile("semua.zip")
    val told = mutableListOf<Pair<Int, Int>>()
    file.outputStream().use { out ->
      writeAllGpx(out, all, store::points, { it.name ?: "Lari sore" }, ZoneId.of("Asia/Jakarta")) { done, of -> told += done to of }
    }
    assertEquals(3 to 3, told.last())
    val names = ZipFile(file).use { zip -> zip.entries().toList().map { it.name } }
    assertEquals(
      listOf("2026-12-30-0524-lari-pagi.gpx", "2026-12-30-1057-lari-pagi.gpx", "2026-12-31-0524-lari-sore.gpx"),
      names,
    )

    val other = inMemoryDatabase()
    assertEquals(3, import(file.path, Importer(other.recordings())).added)
    val back = RecordingStore(other.recordings()).finished().first()
    all.zip(back).forEach { (before, after) ->
      assertEquals(before.activity, after.activity)
      assertEquals(before.startedAtMs, after.startedAtMs)
      assertTrue(abs(before.distanceM - after.distanceM) < 5)
      assertTrue(abs(before.movingMs - after.movingMs) < 3_000)
    }
    // And on the same phone nothing is added twice.
    assertEquals(3, import(file.path, importer).known)
    other.close()
    database.close()
  }

  /** The start is only hidden from others. */
  @Test
  fun theWholeWayIsInIt() = runBlocking {
    val database = inMemoryDatabase()
    Importer(database.recordings()).add(gpx(seconds = 600).inputStream())
    val store = RecordingStore(database.recordings())
    val file = folder.newFile()
    file.outputStream().use { writeAllGpx(it, store.finished().first(), store::points, { "x" }, ZoneId.of("UTC")) }
    val text = ZipFile(file).use { zip -> zip.getInputStream(zip.entries().nextElement()).readBytes().decodeToString() }
    assertEquals(601, Regex("<trkpt").findAll(text).count())
    database.close()
  }

  @Test
  fun twoOnTheSameMinuteGetTheirOwnFile() = runBlocking {
    val database = inMemoryDatabase()
    val store = RecordingStore(database.recordings())
    repeat(2) { store.finish(store.begin(ActivityType.RUN, START_MS), START_MS + 1, com.lopa.app.data.Checkpoint(1.0, 1, 0, 0)) }
    val file = folder.newFile()
    file.outputStream().use { writeAllGpx(it, store.finished().first(), store::points, { "Lari" }, ZoneId.of("UTC")) }
    assertEquals(
      listOf("2026-12-29-2224-lari-2.gpx", "2026-12-29-2224-lari.gpx"),
      ZipFile(file).use { zip -> zip.entries().toList().map { it.name }.sorted() },
    )
    database.close()
  }
}
