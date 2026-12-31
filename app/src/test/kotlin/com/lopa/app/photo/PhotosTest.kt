package com.lopa.app.photo

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhotosTest {
  @get:Rule val folder = TemporaryFolder()

  private val database = inMemoryDatabase()
  private val files by lazy { PhotoFolder(folder.root.resolve("photos")) }
  private var now = 1L
  private val photos by lazy { Photos(database.photos(), files, now = { now++ }) }

  @After fun close() = database.close()

  @Test
  fun photosStayInTheOrderTheyWereAdded() = runBlocking {
    val ids = List(3) { photos.add("run", byteArrayOf(it.toByte())) }
    photos.add("other", byteArrayOf(9))
    assertEquals(ids, photos.of("run").first().map { it.id })
    assertArrayEquals(byteArrayOf(1), files.read(ids[1]))
  }

  @Test
  fun aDeletedPhotoLeavesNoFile() = runBlocking {
    val id = photos.add("run", byteArrayOf(1))
    photos.delete(id)
    assertEquals(emptyList<Photo>(), photos.of("run").first())
    assertEquals(emptySet<String>(), files.all())
  }

  @Test
  fun photosGoWithTheirRecording() = runBlocking {
    val store = RecordingStore(database.recordings())
    val run = store.begin(ActivityType.RUN, 1)
    store.finish(run, 2, Checkpoint(0.0, 0, 0, 0))
    photos.add(run, byteArrayOf(1))
    val kept = photos.add("other", byteArrayOf(2))
    store.delete(run)
    photos.tidy()
    assertEquals(emptyList<Photo>(), photos.of(run).first())
    assertEquals(setOf(kept), files.all())
  }

  @Test
  fun aMissingFileReadsAsNothing() {
    assertNull(files.read("nowhere"))
    files.delete("nowhere")
  }

  @Test
  fun aPhotoIsMadeSmallerUntilItIsLightEnough() {
    val tried = mutableListOf<Pair<Int, Int>>()
    val light = lightEnough(most = 300_000) { side, quality ->
      tried += side to quality
      ByteArray(side * side * quality / 400)
    }
    assertTrue(light.size <= 300_000)
    assertEquals(1600 to 85, tried.first())
    assertTrue(tried.zipWithNext().all { (a, b) -> b.first < a.first || b.second < a.second })
    assertEquals(10, lightEnough(most = 300_000) { _, _ -> ByteArray(10) }.size)
  }

  /** Even a photo that never gets light enough is better than none. */
  @Test
  fun theSmallestTryIsKeptWhenNothingIsLightEnough() {
    assertEquals(500_000, lightEnough(most = 300_000) { _, _ -> ByteArray(500_000) }.size)
  }

  @Test
  fun aPhotoKeepsItsShape() {
    assertEquals(1600 to 1200, fitted(4000, 3000, 1600))
    assertEquals(900 to 1600, fitted(2160, 3840, 1600))
    assertEquals(800 to 600, fitted(800, 600, 1600))
    assertEquals(1600 to 1, fitted(20_000, 3, 1600))
  }
}
