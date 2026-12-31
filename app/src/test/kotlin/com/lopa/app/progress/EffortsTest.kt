package com.lopa.app.progress

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Edits
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.ONE_KM
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class EffortsTest {

  private val phone = inMemoryDatabase()
  private val store = RecordingStore(phone.recordings())
  private val efforts = Efforts(phone.efforts(), phone.recordings())

  @After fun close() = phone.close()

  @Test
  fun aFinishedRunGetsItsBestEfforts() = keepingUp {
    val id = finished { run(5_050.0, 1_515) }
    val found = waitFor { it.size == 2 }
    assertEquals(setOf(ONE_KM, FIVE_KM), found.map { it.distance }.toSet())
    val five = found.single { it.distance == FIVE_KM }
    assertEquals(id, five.recordingId)
    assertEquals(7L, five.startedAtMs)
    assertEquals(1_500_000.0, five.movingMs.toDouble(), 1_000.0)
  }

  @Test
  fun aWalkHasNoRecordsUntilItIsARun() = keepingUp {
    val id = finished { run(1_050.0, 315) }
    waitFor { it.size == 1 }
    store.edit(id, Edits(ActivityType.WALK, null, null))
    waitFor { it.isEmpty() }
    store.edit(id, Edits(ActivityType.RUN, null, null))
    waitFor { it.size == 1 }
  }

  @Test
  fun deletingTheHolderGivesTheRecordBack() = keepingUp {
    val slow = finished(startedAtMs = 1) { run(1_050.0, 420) }
    val fast = finished(startedAtMs = 2) { run(1_050.0, 294) }
    waitFor { it.size == 2 }
    assertEquals(fast, recordsOf(efforts.ofRuns.first()).getValue(ONE_KM).recordingId)
    store.delete(fast)
    waitFor { it.size == 1 }
    assertEquals(slow, recordsOf(efforts.ofRuns.first()).getValue(ONE_KM).recordingId)
    assertEquals(emptyList<String>(), phone.efforts().waiting(BEST_EFFORTS_VERSION).first())
  }

  @Test
  fun aRunIsLookedAtOnceUnlessTheCalculationIsNewer() = runBlocking {
    finished { run(1_050.0, 315) }
    val keeping = launch { efforts.keepUp() }
    waitFor { it.size == 1 }
    keeping.cancelAndJoin()
    assertEquals(0, phone.efforts().waiting(BEST_EFFORTS_VERSION).first().size)
    assertEquals(1, phone.efforts().waiting(BEST_EFFORTS_VERSION + 1).first().size)
    // Finding efforts is not a change that the server has to know.
    assertEquals(1, store.finished().first().single().effortsVersion)
    assertEquals(7L, store.finished().first().single().startedAtMs)
  }

  @Test
  fun aRunWithoutADistanceIsNotTriedForever() = keepingUp {
    finished { run(300.0, 100) }
    withTimeout(5_000) { phone.efforts().waiting(BEST_EFFORTS_VERSION).first { it.isEmpty() } }
    assertEquals(emptyList<Effort>(), efforts.ofRuns.first())
  }

  @Test
  fun aRunFromTheServerIsLookedAtAgain() = keepingUp {
    val id = finished { run(1_050.0, 315) }
    waitFor { it.size == 1 }
    val dao = phone.recordings()
    val run = dao.withDeleted(id)!!
    dao.replaceOlder(
      run.copy(updatedAtMs = run.updatedAtMs + 1, effortsVersion = 0),
      dao.points(id).map { it.copy(id = 0) },
      dao.splits(id),
    )
    withTimeout(5_000) { phone.efforts().waiting(BEST_EFFORTS_VERSION).first { it.isEmpty() } }
    assertEquals(1, efforts.ofRuns.first().size)
  }

  private fun keepingUp(test: suspend CoroutineScope.() -> Unit) = runBlocking {
    val keeping: Job = launch { efforts.keepUp() }
    test()
    keeping.cancelAndJoin()
  }

  private suspend fun waitFor(enough: (List<Effort>) -> Boolean) =
    withTimeout(5_000) { efforts.ofRuns.first(enough) }

  private suspend fun finished(startedAtMs: Long = 7, run: TrackedRun.() -> Unit): String {
    val tracked = TrackedRun().apply(run)
    val id = store.begin(ActivityType.RUN, startedAtMs)
    store.save(id, tracked.points.map { it.copy(recordingId = id) }, tracked.totals)
    store.finish(id, startedAtMs + tracked.totals.movingMs, tracked.totals)
    return id
  }
}
