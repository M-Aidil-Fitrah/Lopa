package com.lopa.app.backup

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.Edits
import com.lopa.app.data.Lap
import com.lopa.app.data.LapKind
import com.lopa.app.data.LopaDatabase
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.Split
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.photo.MemoryFiles
import com.lopa.app.photo.Photos
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
  private var clock = 1_800_000_000_000
  private val folder = MemoryFolder()

  private inner class Phone {
    val database: LopaDatabase = inMemoryDatabase()
    val store = RecordingStore(database.recordings(), now = { clock++ })
    val photos = Photos(database.photos(), MemoryFiles(), now = { clock++ })
    val items = database.items()
    val backup = Backup(database.recordings(), items, photos)

    suspend fun run(startedAtMs: Long = 1_798_583_040_000): String {
      val id = store.begin(ActivityType.RUN, startedAtMs)
      val points = List(3) { PointEntity(0, id, it / 2, it * 1_000L, startedAtMs + it * 1_000, -6.2, 106.8 + it, 12.0, 4f, 2.5f) }
      store.save(id, points, Checkpoint(1_000.0, 300_000, 3, 1_000))
      store.finish(
        id,
        startedAtMs + 300_000,
        Checkpoint(
          1_000.0, 300_000, 3, 1_000, 800, listOf(Split(1, 300_000, 800)),
          listOf(Lap(LapKind.MARKED, 500.0, 150_000)), listOf(160, 160),
        ),
      )
      return id
    }

    suspend fun all() = store.finished().first()
  }

  private val phone = Phone()
  private val other = Phone()

  @After
  fun close() {
    phone.database.close()
    other.database.close()
  }

  /** What stage twelve promises: everything comes back on another phone. */
  @Test
  fun everythingComesBack() = runBlocking {
    val id = phone.run()
    phone.store.edit(id, Edits(ActivityType.WALK, "Jalan pagi", null, shoeId = "s", hidesStart = false))
    val photo = phone.photos.add(id, byteArrayOf(1, 2, 3))
    phone.items.write("goal", "g", """{"km":5}""", clock++)
    phone.items.write("goal", "gone", "x", clock++)
    phone.items.write("goal", "gone", null, clock++)
    phone.backup.save(folder)

    assertEquals(1, other.backup.missing(folder))
    assertEquals(1, other.backup.restore(folder))
    val here = phone.all().single()
    // The server does not know yet what came from a folder.
    assertEquals(here.copy(syncedAtMs = null), other.all().single())
    assertEquals(phone.store.points(id).map { it.copy(id = 0) }, other.store.points(id).map { it.copy(id = 0) })
    assertEquals(phone.store.splits(id), other.store.splits(id))
    assertEquals(phone.store.laps(id), other.store.laps(id))
    assertEquals(photo, other.photos.of(id).first().single().id)
    assertArrayEquals(byteArrayOf(1, 2, 3), other.photos.read(photo))
    assertEquals(1, other.database.photos().unsent().size)
    assertEquals("""{"km":5}""", other.items.find("goal", "g")!!.body)
    assertEquals(2, other.items.unsent().size)
    assertEquals(0, other.backup.missing(folder))
    assertEquals(0, other.backup.restore(folder))
  }

  @Test
  fun onlyWhatChangedIsWritten() = runBlocking {
    val id = phone.run()
    phone.run(startedAtMs = 1_798_700_000_000)
    phone.photos.add(id, byteArrayOf(1))
    phone.items.write("goal", "g", "1", clock++)
    phone.backup.save(folder)
    val first = folder.written.size
    phone.backup.save(folder)
    assertEquals(first, folder.written.size)

    phone.store.edit(id, Edits(ActivityType.RUN, "Baru", null))
    phone.backup.save(folder)
    assertEquals(first + 1, folder.written.size)
    // The older version is gone.
    assertEquals(2, folder.files.keys.count { it.startsWith("rekaman-") })
    phone.items.write("goal", "g", "2", clock++)
    phone.backup.save(folder)
    assertEquals(1, folder.files.keys.count { it.startsWith("lainnya-") })
    other.backup.restore(folder)
    assertEquals("Baru", other.all().single { it.id == id }.name)
    assertEquals("2", other.items.find("goal", "g")!!.body)
  }

  @Test
  fun aRunThatGoesOnIsLeftOut() = runBlocking {
    phone.store.begin(ActivityType.RUN, 1)
    phone.backup.save(folder)
    assertEquals(0, folder.files.keys.count { it.startsWith("rekaman-") })
  }

  @Test
  fun whatWasDeletedLeavesTheFolder() = runBlocking {
    val id = phone.run()
    val kept = phone.run(startedAtMs = 1_798_700_000_000)
    phone.photos.add(id, byteArrayOf(1))
    val photo = phone.photos.add(kept, byteArrayOf(2))
    phone.backup.save(folder)
    phone.store.delete(id)
    phone.photos.delete(photo)
    phone.backup.save(folder)
    assertTrue(folder.files.keys.none { id in it })
    assertEquals(0, folder.files.keys.count { it.startsWith("foto-") })
    assertEquals(1, other.backup.restore(folder))
  }

  /** A new phone must not empty the backup of the old one before anything was brought back. */
  @Test
  fun aNewPhoneLeavesTheOldBackupAlone() = runBlocking {
    val old = phone.run()
    phone.items.write("goal", "g", "lama", clock++)
    phone.photos.add(old, byteArrayOf(1))
    phone.backup.save(folder)

    other.run(startedAtMs = 1_798_700_000_000)
    other.items.write("shoe", "s", "baru", clock++)
    other.backup.save(folder)
    assertEquals(1, other.backup.missing(folder))
    assertEquals(1, other.backup.restore(folder))
    assertEquals(2, other.all().size)
    assertEquals("lama", other.items.find("goal", "g")!!.body)
    assertEquals("baru", other.items.find("shoe", "s")!!.body)
    assertEquals(1, other.photos.all().size)
  }

  @Test
  fun theNewestVersionWinsWhenBringingBack() = runBlocking {
    val id = phone.run()
    phone.backup.save(folder)
    other.backup.restore(folder)
    other.store.edit(id, Edits(ActivityType.RUN, "Di HP", null))
    other.items.write("goal", "g", "Di HP", clock++)
    assertEquals(0, other.backup.restore(folder))
    assertEquals("Di HP", other.all().single().name)

    // An older phone does not put its version over a newer one.
    other.backup.save(folder)
    phone.backup.save(folder)
    val third = Phone()
    third.backup.restore(folder)
    assertEquals("Di HP", third.all().single().name)
    third.database.close()
  }

  @Test
  fun strangeAndBrokenFilesAreSkipped() = runBlocking {
    val id = phone.run()
    phone.run(startedAtMs = 1_798_700_000_000)
    phone.backup.save(folder)
    folder.files["liburan.jpg"] = byteArrayOf(1)
    folder.files["rekaman-x.json.gz"] = byteArrayOf(1)
    folder.files[folder.files.keys.single { id in it }] = byteArrayOf(9, 9)
    assertEquals(1, other.backup.restore(folder))
    assertNull(other.all().find { it.id == id })
    phone.backup.save(folder)
    assertTrue("liburan.jpg" in folder.files)
  }

  @Test
  fun aFullFolderKeepsWhatIsThere() = runBlocking {
    val id = phone.run()
    phone.backup.save(folder)
    phone.store.edit(id, Edits(ActivityType.RUN, "Baru", null))
    folder.fullAfter = folder.written.size
    assertThrows(IOException::class.java) { runBlocking { phone.backup.save(folder) } }
    assertEquals(1, other.backup.restore(folder))
    assertNull(other.all().single().name)
  }

  @Test
  fun progressIsTold() = runBlocking {
    repeat(3) { phone.run(startedAtMs = 1_798_583_040_000 + it * 86_400_000L) }
    val told = mutableListOf<Pair<Int, Int>>()
    phone.backup.save(folder) { done, of -> told += done to of }
    assertEquals(listOf(0 to 3, 1 to 3, 2 to 3, 3 to 3), told)
    told.clear()
    other.backup.restore(folder) { done, of -> told += done to of }
    assertEquals(3 to 3, told.last())
  }
}
