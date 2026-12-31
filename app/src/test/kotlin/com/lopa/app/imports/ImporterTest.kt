package com.lopa.app.imports

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Edits
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.progress.Efforts
import com.lopa.app.data.RaceDistance
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImporterTest {
  private val database = inMemoryDatabase()
  private val dao = database.recordings()
  private val store = RecordingStore(dao, now = { NOW })
  private val importer = Importer(dao, now = { NOW })

  @After fun close() = database.close()

  private suspend fun add(file: ByteArray, bringBack: Boolean = false) =
    importer.add(file.inputStream(), bringBack = bringBack)

  private suspend fun all() = store.finished().first()

  @Test
  fun aFileBecomesARecording() = runBlocking {
    assertEquals(listOf(Arrival.ADDED), add(gpx(seconds = 600, cadence = 80)))
    val run = all().single()
    assertEquals("Lari pagi", run.name)
    assertEquals(ActivityType.RUN, run.activity)
    assertEquals(START_MS, run.startedAtMs)
    assertEquals(START_MS + 600_000, run.endedAtMs)
    assertEquals(1_500.0, run.distanceM, 5.0)
    assertEquals(600_000, run.movingMs)
    assertEquals(1_600.0, run.steps.toDouble(), 5.0)
    assertEquals(NOW, run.updatedAtMs)
    assertNull(run.syncedAtMs)
    assertTrue(run.hidesStart)
    assertEquals(601, store.points(run.id).size)
    assertEquals(1, store.splits(run.id).size)
    assertEquals(10, run.rhythm!!.split(',').size)
  }

  @Test
  fun theSameRunIsNotAddedTwice() = runBlocking {
    add(gpx(seconds = 600))
    assertEquals(listOf(Arrival.KNOWN), add(gpx(seconds = 600)))
    // The same run from the watch, which started a little later.
    assertEquals(listOf(Arrival.KNOWN), add(gpx(seconds = 580, startMs = START_MS + 9_000)))
    assertEquals(listOf(Arrival.ADDED), add(gpx(seconds = 600, startMs = START_MS + 610_000)))
    assertEquals(2, all().size)
  }

  @Test
  fun aRunThatLopaRecordedItselfIsKnown() = runBlocking {
    val id = store.begin(ActivityType.RUN, START_MS - 20_000)
    store.finish(id, START_MS + 640_000, com.lopa.app.data.Checkpoint(1_500.0, 600_000, 600, 1_000))
    assertEquals(listOf(Arrival.KNOWN), add(gpx(seconds = 600), bringBack = true))
    assertEquals(id, all().single().id)
  }

  @Test
  fun whatWasDeletedComesBackOnlyWhenAskedFor() = runBlocking {
    add(gpx())
    val id = all().single().id
    store.delete(id)
    assertEquals(listOf(Arrival.KNOWN), add(gpx()))
    assertEquals(0, all().size)
    assertEquals(listOf(Arrival.ADDED), add(gpx(), bringBack = true))
    val back = all().single()
    assertNull(back.deletedAtMs)
    assertTrue(back.updatedAtMs > NOW)
    assertEquals(601, store.points(back.id).size)
  }

  @Test
  fun changesToAnImportedRunStay() = runBlocking {
    add(gpx())
    val id = all().single().id
    store.edit(id, Edits(ActivityType.WALK, "Jalan santai", null))
    add(gpx())
    assertEquals("Jalan santai", all().single().name)
  }

  /** Two phones with the same file make one recording on the server. */
  @Test
  fun theSameFileGetsTheSameId() = runBlocking {
    add(gpx())
    val other = inMemoryDatabase()
    Importer(other.recordings()).add(gpx().inputStream())
    assertEquals(all().single().id, other.recordings().versions().single().id)
    add(gpx(startMs = START_MS + 86_400_000))
    val (a, b) = all()
    assertNotEquals(a.id, b.id)
    other.close()
  }

  @Test
  fun filesThatAreNoRuns() = runBlocking {
    assertEquals(listOf(Arrival.BROKEN), add("halo".encodeToByteArray()))
    assertEquals(listOf(Arrival.OTHER_SPORT), add(gpx(type = "cycling")))
    assertEquals(listOf(Arrival.OTHER_SPORT), add(gpx(type = null, metersPerSecond = 8.0)))
    assertEquals(listOf(Arrival.EMPTY), add("<gpx><rte/></gpx>".encodeToByteArray()))
    assertEquals(listOf(Arrival.EMPTY), add(gpx(metersPerSecond = 0.0)))
    assertEquals(0, all().size)
  }

  @Test
  fun theListOfAnArchiveKnowsBetter() = runBlocking {
    importer.add(gpx(name = "x", type = null, metersPerSecond = 1.5).inputStream(), "Sore di taman", Sport.RUN)
    val run = all().single()
    assertEquals("Sore di taman", run.name)
    assertEquals(ActivityType.RUN, run.activity)
  }

  /** What stage twelve promises: records count what came from elsewhere, on the day it was run. */
  @Test
  fun anImportedRunCanBeARecord() = runBlocking {
    add(gpx(seconds = 600))
    val efforts = Efforts(database.efforts(), dao)
    val job = launch { efforts.keepUp() }
    val best = efforts.ofRuns.first { it.isNotEmpty() }.single { it.distance == RaceDistance.ONE_KM }
    job.cancel()
    assertEquals(400_000.0, best.movingMs.toDouble(), 3_000.0)
    assertEquals(START_MS, best.startedAtMs)
  }

  private companion object {
    const val NOW = 1_800_000_000_000
  }
}
