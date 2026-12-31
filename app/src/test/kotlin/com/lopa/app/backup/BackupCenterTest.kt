package com.lopa.app.backup

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.photo.MemoryFiles
import com.lopa.app.photo.Photos
import com.lopa.app.sync.FakePreferences
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCenterTest {
  private val database = inMemoryDatabase()
  private val folder = MemoryFolder()
  private val preferences = FakePreferences()
  private var clock = 1_800_000_000_000
  private var scheduled = 0
  private var gone = false
  private val store = RecordingStore(database.recordings(), now = { clock++ })

  private fun center() =
    BackupCenter(
      Backup(database.recordings(), database.items(), Photos(database.photos(), MemoryFiles())),
      database.recordings(),
      preferences,
      open = { if (gone) throw IOException("Gone") else folder },
      schedule = { scheduled++ },
      now = { clock++ },
    )

  @After fun close() = database.close()

  private suspend fun run() =
    store.finish(store.begin(ActivityType.RUN, clock), clock + 1, Checkpoint(1.0, 1, 0, 0))

  @Test
  fun nothingHappensWithoutAFolder() = runBlocking {
    val center = center()
    run()
    center.changed()
    center.save()
    assertEquals(0, scheduled)
    assertEquals(0, folder.files.size)
    assertNull(center.status.value.folder)
  }

  @Test
  fun everyRunIsSavedOnceThereIsAFolder() = runBlocking {
    val center = center()
    run()
    center.use("dokumen")
    assertEquals(1, scheduled)
    assertEquals(1, center.waiting.first())
    center.save()
    val status = center.status.value
    assertEquals("dokumen", status.folder)
    assertEquals(folder.files.values.sumOf { it.size }.toLong(), status.bytes)
    assertTrue(status.lastSavedAtMs!! >= 1_800_000_000_000)
    assertEquals(0, center.waiting.first())
    run()
    assertEquals(1, center.waiting.first())
    center.changed()
    assertEquals(2, scheduled)
    // It is still known after the app was closed, and what waits is not forgotten.
    assertEquals(status, center().status.value)
    center().saveWaiting()
    assertEquals(3, scheduled)
    center.save()
    center.saveWaiting()
    assertEquals(3, scheduled)
  }

  @Test
  fun aFolderThatIsGoneIsSaid() = runBlocking {
    val center = center()
    center.use("dokumen")
    gone = true
    center.save()
    assertEquals(BackupProblem.NO_FOLDER, center.status.value.problem)
    assertNull(center.status.value.lastSavedAtMs)
    gone = false
    folder.fullAfter = 0
    run()
    center.save()
    assertEquals(BackupProblem.NOT_WRITTEN, center.status.value.problem)
    folder.fullAfter = 100
    center.save()
    assertNull(center.status.value.problem)
  }

  @Test
  fun bringingBackKeepsTheFolder() = runBlocking {
    val old = inMemoryDatabase()
    val oldStore = RecordingStore(old.recordings())
    repeat(2) { oldStore.finish(oldStore.begin(ActivityType.RUN, 1L + it), 5, Checkpoint(1.0, 1, 0, 0)) }
    Backup(old.recordings(), old.items(), Photos(old.photos(), MemoryFiles())).save(folder)
    old.close()

    val center = center()
    center.restore("dokumen")
    assertEquals(2, center.work.value.restored)
    assertNull(center.work.value.doing)
    assertEquals("dokumen", center.status.value.folder)
    assertEquals(2, store.finished().first().size)
  }

  /** Picking the folder of the old phone on a new one. */
  @Test
  fun whatIsOnlyInTheFolderIsCounted() = runBlocking {
    val center = center()
    run()
    center.use("dokumen")
    center.save()
    val id = store.finished().first().single().id
    database.recordings().deleteForever(id)
    center.save()
    assertEquals(1, center.status.value.canRestore)
    center.restore("dokumen")
    assertEquals(0, center.status.value.canRestore)
  }

  @Test
  fun aFolderWithoutABackup() = runBlocking {
    val center = center()
    folder.files["liburan.jpg"] = byteArrayOf(1)
    center.restore("dokumen")
    assertEquals(BackupProblem.NO_BACKUP, center.work.value.problem)
    assertNull(center.work.value.restored)
    assertNull(center.status.value.folder)
    gone = true
    center.restore("dokumen")
    assertEquals(BackupProblem.NO_FOLDER, center.work.value.problem)
  }
}
