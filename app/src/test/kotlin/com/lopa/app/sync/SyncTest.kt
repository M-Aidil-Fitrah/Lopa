package com.lopa.app.sync

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.Edits
import com.lopa.app.data.Feel
import com.lopa.app.data.Lap
import com.lopa.app.data.LapKind
import com.lopa.app.data.LopaDatabase
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.Split
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.photo.MemoryFiles
import com.lopa.app.photo.Photos
import com.lopa.app.training.Intervals
import com.lopa.app.training.toJson
import com.lopa.app.training.workoutOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncTest {

  private var now = 10L
  private val phone = inMemoryDatabase()
  private val store = RecordingStore(phone.recordings(), now = { now })
  private val server = FakeServer()
  private val photos = Photos(phone.photos(), MemoryFiles(), now = { now })
  private val sync = Sync(phone.recordings(), phone.items(), photos)

  @After fun close() = phone.close()

  @Test
  fun finishedRecordingsAreSentOnce() = runBlocking {
    val id = finishedRun()
    store.begin(ActivityType.RUN, startedAtMs = 5)
    assertEquals(1, unsent())

    sync.sendAll(server)
    assertEquals(0, unsent())
    sync.sendAll(server)
    assertEquals(listOf(id), server.sent.map { it.id })
    assertEquals(2, server.sent.single().points.size)
    assertEquals(listOf(1), server.sent.single().splits.map { it.km })
  }

  @Test
  fun aWorkoutAndItsLapsComeBackFromTheServer() = runBlocking {
    val laps = listOf(Lap(LapKind.WARM_UP, 1_000.0, 330_000), Lap(LapKind.REPEAT, 400.0, 116_000))
    val id = store.begin(ActivityType.RUN, startedAtMs = 5, workout = Intervals().toJson())
    store.finish(id, 500_000, Checkpoint(1_400.0, 446_000, 0, 0, laps = laps))
    sync.sendAll(server)

    val other = inMemoryDatabase()
    syncOf(other).restore(server)
    val there = RecordingStore(other.recordings())
    assertEquals(Intervals(), workoutOf(there.recording(id).first()!!.workout))
    assertEquals(laps, there.laps(id))
    other.close()
  }

  @Test
  fun anEditIsSentAgain() = runBlocking {
    val id = finishedRun()
    sync.sendAll(server)
    now = 20
    store.edit(id, Edits(ActivityType.WALK, "Taman", Feel.EASY))
    assertEquals(1, unsent())
    sync.sendAll(server)
    assertEquals("Taman", server.kept.getValue(id).name)
    assertEquals("WALK", server.kept.getValue(id).activity)
    assertEquals(0, unsent())
  }

  @Test
  fun anEditWhileSendingIsNotForgotten() = runBlocking {
    val id = finishedRun()
    server.whileSending = {
      server.whileSending = {}
      now = 30
      store.edit(id, Edits(ActivityType.RUN, "Baru", null))
    }
    sync.sendAll(server)
    assertEquals(1, unsent())
    sync.sendAll(server)
    assertEquals("Baru", server.kept.getValue(id).name)
  }

  @Test
  fun deletingReachesTheServerWithoutTheRoute() = runBlocking {
    val id = finishedRun()
    sync.sendAll(server)
    now = 40
    store.delete(id)
    sync.sendAll(server)
    val left = server.kept.getValue(id)
    assertEquals(40L, left.deletedAtMs)
    assertTrue(left.points.isEmpty() && left.splits.isEmpty())
    assertEquals(0, unsent())
  }

  @Test
  fun aServerThatIsDownLosesNothingAndGetsItOnce() = runBlocking {
    val id = finishedRun()
    server.problem = SyncProblem.UNREACHABLE
    try {
      sync.sendAll(server)
      throw AssertionError("should fail")
    } catch (failure: SyncException) {
      assertEquals(SyncProblem.UNREACHABLE, failure.problem)
    }
    assertEquals(1, unsent())
    server.problem = null
    sync.sendAll(server)
    assertEquals(listOf(id), server.sent.map { it.id })
    assertEquals(0, unsent())
  }

  @Test
  fun aNewerVersionOnTheServerWins() = runBlocking {
    val id = finishedRun()
    sync.sendAll(server)
    server.kept[id] = server.kept.getValue(id).copy(name = "Dari HP lain", updatedAtMs = 99)
    now = 50
    store.edit(id, Edits(ActivityType.RUN, "Lama", null))
    sync.sendAll(server)
    val run = store.recording(id).first()!!
    assertEquals("Dari HP lain", run.name)
    assertEquals(99, run.updatedAtMs)
    assertEquals(2, store.route(id).size)
    assertEquals(0, unsent())
  }

  @Test
  fun oneRefusedRecordingDoesNotHoldUpTheRest() = runBlocking {
    val bad = finishedRun(startedAtMs = 1)
    val good = finishedRun(startedAtMs = 2)
    server.refuses = bad
    assertEquals(1, sync.sendAll(server))
    assertEquals(setOf(good), server.kept.keys)
    assertEquals(1, unsent())
  }

  @Test
  fun aNewPhoneGetsEverythingBack() = runBlocking {
    val id = finishedRun()
    now = 20
    store.edit(id, Edits(ActivityType.WALK, "Taman", Feel.HARD))
    val gone = finishedRun(startedAtMs = 7)
    store.delete(gone)
    sync.sendAll(server)

    val newPhone = inMemoryDatabase()
    val steps = mutableListOf<Pair<Int, Int>>()
    val restored = syncOf(newPhone).restore(server) { done, of -> steps += done to of }
    val newStore = RecordingStore(newPhone.recordings())
    assertEquals(1, restored)
    assertEquals(listOf(0 to 1, 1 to 1), steps)
    val before = store.recording(id).first()!!
    assertEquals(before, newStore.recording(id).first()!!)
    assertEquals(store.route(id), newStore.route(id))
    assertEquals(store.splits(id), newStore.splits(id))
    assertEquals(
      phone.recordings().points(id).map { it.copy(id = 0) },
      newPhone.recordings().points(id).map { it.copy(id = 0) },
    )
    assertEquals(listOf(id), newStore.finished().first().map { it.id })
    assertEquals(0, newPhone.recordings().unsentCount().first())
    assertEquals(0, syncOf(newPhone).restore(server))
    newPhone.close()
  }

  @Test
  fun restoringKeepsWhatIsNewerOnThePhone() = runBlocking {
    val id = finishedRun()
    val local = finishedRun(startedAtMs = 8)
    val removed = finishedRun(startedAtMs = 9)
    sync.sendAll(server)
    now = 60
    store.edit(id, Edits(ActivityType.RUN, "Lebih baru", null))
    store.delete(removed)
    server.kept.remove(local)
    assertEquals(0, sync.restore(server))
    assertEquals("Lebih baru", store.recording(id).first()!!.name)
    assertNull(store.recording(removed).first())
    assertEquals(setOf(id, local), store.finished().first().map { it.id }.toSet())
    assertEquals(2, unsent())
  }

  @Test
  fun restoringAlsoBringsDeletions() = runBlocking {
    val id = finishedRun()
    sync.sendAll(server)
    server.kept[id] =
      server.kept.getValue(id).copy(deletedAtMs = 70, updatedAtMs = 70, points = emptyList(), splits = emptyList())
    sync.restore(server)
    assertNull(store.recording(id).first())
    assertEquals(emptyList<Any>(), store.route(id))
  }

  /** After connecting to another one, or after an old backup was put back. */
  @Test
  fun whatTheServerLacksIsSentAgain() = runBlocking {
    val lost = finishedRun(startedAtMs = 1)
    val outdated = finishedRun(startedAtMs = 2)
    val same = finishedRun(startedAtMs = 3)
    val gone = finishedRun(startedAtMs = 4)
    now = 20
    store.edit(outdated, Edits(ActivityType.RUN, "Baru", null))
    store.delete(gone)
    sync.sendAll(server)
    assertEquals(0, sync.compare(server))
    assertEquals(0, unsent())

    server.kept.remove(lost)
    server.kept.remove(gone)
    server.kept[outdated] = server.kept.getValue(outdated).copy(name = null, updatedAtMs = 10)
    server.sent.clear()
    assertEquals(0, sync.compare(server))
    sync.sendAll(server)
    assertEquals(setOf(lost, outdated), server.sent.map { it.id }.toSet())
    assertEquals(setOf(lost, outdated, same), server.kept.keys)
    assertEquals("Baru", server.kept.getValue(outdated).name)
  }

  @Test
  fun comparingTellsWhatCanBeRestored() = runBlocking {
    finishedRun()
    val gone = finishedRun(startedAtMs = 2)
    store.delete(gone)
    sync.sendAll(server)
    val newPhone = inMemoryDatabase()
    assertEquals(1, syncOf(newPhone).compare(server))
    newPhone.close()
  }

  @Test
  fun aClockThatRunsBackHidesNoChange() = runBlocking {
    val id = finishedRun()
    sync.sendAll(server)
    now = 3
    store.edit(id, Edits(ActivityType.RUN, "Mundur", null))
    sync.sendAll(server)
    assertEquals("Mundur", server.kept.getValue(id).name)
    // Twice in the same millisecond is no different.
    store.edit(id, Edits(ActivityType.RUN, "Lagi", null))
    sync.sendAll(server)
    assertEquals("Lagi", server.kept.getValue(id).name)
    store.delete(id)
    sync.sendAll(server)
    assertEquals(null, server.kept.getValue(id).name)
    assertEquals(0, unsent())
  }

  @Test
  fun changesAreAnnounced() = runBlocking {
    var changes = 0
    val watched = RecordingStore(phone.recordings(), now = { now }, onChange = { changes++ })
    val id = watched.begin(ActivityType.RUN, 1)
    watched.save(id, emptyList(), Checkpoint(1.0, 1, 0, 0))
    assertEquals(0, changes)
    watched.finish(id, 2, Checkpoint(1.0, 1, 0, 0))
    watched.edit(id, Edits(ActivityType.RUN, null, null))
    watched.delete(id)
    assertEquals(3, changes)
  }

  private suspend fun unsent() = phone.recordings().unsentCount().first()

  private suspend fun finishedRun(startedAtMs: Long = 1): String {
    val id = store.begin(ActivityType.RUN, startedAtMs)
    val points =
      listOf(
        PointEntity(0, id, 0, 100, 1_100, -6.2186123456789, 106.8022987654321, 12.25, 4.2f, 2.875f),
        PointEntity(0, id, 1, 200, 1_200, -6.2187, 106.8023, null, 3.79f, null),
      )
    store.save(id, points, Checkpoint(1_020.5, 330_000, 2, 100, steps = 940, splits = listOf(Split(1, 324_000, 921))))
    store.finish(id, startedAtMs + 5_000, Checkpoint(1_020.5, 330_000, 2, 100, 940, listOf(Split(1, 324_000, 921))))
    return id
  }

  @Test
  fun whatWasPickedAfterTheRunComesBackToo() = runBlocking {
    val id = store.begin(ActivityType.WALK, startedAtMs = 5)
    store.finish(id, 500_000, Checkpoint(400.0, 146_000, 0, 0, steps = 280, rhythm = listOf(110, 112, 58)))
    store.edit(id, Edits(ActivityType.WALK, null, null, shoeId = "daily", hidesStart = false))
    sync.sendAll(server)

    val other = inMemoryDatabase()
    syncOf(other).restore(server)
    val there = RecordingStore(other.recordings()).recording(id).first()!!
    assertEquals("daily", there.shoeId)
    assertEquals(false, there.hidesStart)
    assertEquals("110,112,58", there.rhythm)
    other.close()
  }

  @Test
  fun photosAreSentOnceAndComeBack() = runBlocking {
    val id = finishedRun()
    val photo = photos.add(id, JPEG)
    assertEquals(1, photos.unsentCount.first())
    sync.sendAll(server)
    sync.sendAll(server)
    assertEquals(0, photos.unsentCount.first())
    assertEquals(1, server.photosSent)

    val other = inMemoryDatabase()
    val files = MemoryFiles()
    val there = Photos(other.photos(), files)
    val restoring = Sync(other.recordings(), other.items(), there)
    assertEquals(1, restoring.compare(server))
    restoring.restore(server)
    assertEquals(listOf(photo), there.of(id).first().map { it.id })
    assertArrayEquals(JPEG, files.read(photo))
    assertEquals(0, there.unsentCount.first())
    assertEquals(0, restoring.compare(server))
    other.close()
  }

  @Test
  fun aPhotoThatIsStillMissingIsFetchedTheNextTime() = runBlocking {
    val id = finishedRun()
    photos.add(id, JPEG)
    sync.sendAll(server)
    val other = inMemoryDatabase()
    val there = Photos(other.photos(), MemoryFiles())
    val restoring = Sync(other.recordings(), other.items(), there)
    server.losesPhotos = true
    restoring.restore(server)
    assertEquals(1, restoring.compare(server))
    server.losesPhotos = false
    restoring.restore(server)
    assertEquals(1, there.of(id).first().size)
    other.close()
  }

  @Test
  fun aDeletedPhotoIsGoneOnTheServerAndOnOtherPhones() = runBlocking {
    val id = finishedRun()
    val photo = photos.add(id, JPEG)
    sync.sendAll(server)
    val other = inMemoryDatabase()
    val there = Photos(other.photos(), MemoryFiles())
    val restoring = Sync(other.recordings(), other.items(), there)
    restoring.restore(server)

    photos.delete(photo)
    sync.sendAll(server)
    assertNull(server.photos.getValue(photo).jpeg)
    restoring.restore(server)
    assertEquals(0, there.of(id).first().size)
    other.close()
  }

  @Test
  fun theServerGetsAPhotoAgainThatItLost() = runBlocking {
    val photo = photos.add(finishedRun(), JPEG)
    sync.sendAll(server)
    server.photos.clear()
    sync.compare(server)
    sync.sendAll(server)
    assertTrue(photo in server.photos)
  }

  private fun syncOf(phone: LopaDatabase) =
    Sync(phone.recordings(), phone.items(), Photos(phone.photos(), MemoryFiles()))

  private companion object {
    val JPEG = byteArrayOf(-1, -40, 1, 2, 3)
  }
}
