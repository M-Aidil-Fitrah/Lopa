package com.lopa.app.data

import com.lopa.app.route.RoutePoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RecordingStoreTest {

  private val db = inMemoryDatabase()
  private var now = 0L
  private val store = RecordingStore(db.recordings(), now = { now })

  @After fun close() = db.close()

  @Test
  fun unfinishedKeepsLastCheckpoint() = runBlocking {
    val id = store.begin(ActivityType.RUN, startedAtMs = 1_000)
    store.save(id, listOf(point(id)), Checkpoint(4630.0, 1_500_000, 1, 900))

    val run = store.unfinished()!!
    assertEquals(id, run.id)
    assertEquals(ActivityType.RUN, run.activity)
    assertEquals(4630.0, run.distanceM, 0.0)
    assertEquals(1_500_000, run.movingMs)
    assertEquals(1, run.pointCount)
    assertEquals(900, run.longestGapMs)
    assertEquals(1, db.recordings().pointCount(id))
  }

  @Test
  fun finishedIsNotUnfinished() = runBlocking {
    val id = store.begin(ActivityType.WALK, 1_000)
    store.finish(id, endedAtMs = 2_000, Checkpoint(10.0, 5_000, 0, 0))

    assertNull(store.unfinished())
    val run = store.finished().first().single()
    assertEquals(id, run.id)
    assertEquals(2_000L, run.endedAtMs)
    assertEquals(10.0, run.distanceM, 0.0)
  }

  @Test
  fun finishedAreNewestFirst() = runBlocking {
    val older = finishedRun(startedAtMs = 1_000)
    val newer = finishedRun(startedAtMs = 9_000)
    assertEquals(listOf(newer, older), store.finished().first().map { it.id })
  }

  @Test
  fun theRouteIsReadInTheOrderItWasRun() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    val points = listOf(point(id), point(id).copy(segment = 1, lat = -6.3, lon = 106.9))
    store.save(id, points, Checkpoint(1.0, 1, 2, 0))

    assertEquals(points.map { RoutePoint(it.segment, it.lat, it.lon) }, store.route(id))
    assertEquals(emptyList<RoutePoint>(), store.route("none"))
  }

  @Test
  fun discardRemovesRecordingAndPoints() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    store.save(id, listOf(point(id)), Checkpoint(1.0, 1, 1, 0))
    store.discard(id)

    assertNull(store.unfinished())
    assertEquals(0, db.recordings().pointCount(id))
  }

  @Test
  fun discardLeavesFinishedRunsAlone() = runBlocking {
    val id = finishedRun(startedAtMs = 1_000)
    store.discard(id)
    assertEquals(listOf(id), store.finished().first().map { it.id })
  }

  @Test
  fun finishedRunWaitsForSync() = runBlocking {
    now = 9_000
    finishedRun(startedAtMs = 1_000)

    val run = store.finished().first().single()
    assertEquals(36, run.id.length)
    assertEquals(9_000, run.updatedAtMs)
    assertNull(run.syncedAtMs)
  }

  @Test
  fun lastSegmentIsTheHighestSaved() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    assertNull(store.lastSegment(id))
    store.save(id, listOf(point(id, segment = 0), point(id, segment = 2)), Checkpoint(1.0, 1, 2, 0))
    assertEquals(2, store.lastSegment(id))
  }

  @Test
  fun everySavedPointIsKept() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    repeat(3) { batch -> store.save(id, List(5) { point(id) }, Checkpoint(1.0, 1, (batch + 1) * 5, 0)) }
    assertEquals(15, db.recordings().pointCount(id))
    assertNotNull(store.unfinished())
  }

  @Test
  fun stepsAndSplitsAreSaved() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    val first = Split(1, 340_000)
    val second = Split(2, 332_000)
    store.save(id, emptyList(), Checkpoint(1_100.0, 360_000, 0, 0, 1_000, listOf(first)))
    store.finish(id, 2_000, Checkpoint(2_000.0, 672_000, 0, 0, 1_900, listOf(first, second)))

    assertEquals(1_900, store.finished().first().single().steps)
    assertEquals(listOf(first, second), store.splits(id))
  }

  @Test
  fun keepingAnInterruptedRunKeepsItsSplits() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    val splits = listOf(Split(1, 340_000))
    store.save(id, emptyList(), Checkpoint(1_100.0, 360_000, 0, 0, 1_000, splits))
    store.finish(id, 2_000, store.unfinished()!!.checkpoint())

    assertEquals(splits, store.splits(id))
    assertEquals(1_000, store.finished().first().single().steps)
  }

  @Test
  fun discardRemovesSplits() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    store.save(id, emptyList(), Checkpoint(1_100.0, 360_000, 0, 0, 0, listOf(Split(1, 340_000))))
    store.discard(id)
    assertEquals(emptyList<Split>(), store.splits(id))
  }

  @Test
  fun editChangesWhatTheRunnerChose() = runBlocking {
    val id = finishedRun(startedAtMs = 1_000)
    now = 7_000
    store.edit(id, Edits(ActivityType.WALK, name = "Keliling kampung", feel = Feel.HARD))

    val edited = store.recording(id).first()!!
    assertEquals(ActivityType.WALK, edited.activity)
    assertEquals("Keliling kampung", edited.name)
    assertEquals(Feel.HARD, edited.feel)
    assertEquals(7_000, edited.updatedAtMs)
    assertEquals(10.0, edited.distanceM, 0.0)
  }

  @Test
  fun editCanClearNameAndFeel() = runBlocking {
    val id = finishedRun(startedAtMs = 1_000)
    store.edit(id, Edits(ActivityType.RUN, name = "Lomba", feel = Feel.VERY_HARD))
    store.edit(id, Edits(ActivityType.RUN, name = null, feel = null))

    val edited = store.recording(id).first()!!
    assertNull(edited.name)
    assertNull(edited.feel)
  }

  @Test
  fun unfinishedRunIsNotOpenedAsARecording() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    assertNull(store.recording(id).first())
  }

  @Test
  fun deletedRunIsGoneFromTheApp() = runBlocking {
    val kept = finishedRun(startedAtMs = 1_000)
    val id = finishedRun(startedAtMs = 2_000)
    store.delete(id)

    assertEquals(listOf(kept), store.finished().first().map { it.id })
    assertNull(store.recording(id).first())
  }

  @Test
  fun deletedRunLeavesOnlyAMarkForSync() = runBlocking {
    val id = store.begin(ActivityType.RUN, 1_000)
    val totals = Checkpoint(1_100.0, 360_000, 1, 0, 0, listOf(Split(1, 340_000)))
    store.save(id, listOf(point(id)), totals)
    store.finish(id, 2_000, totals)
    store.edit(id, Edits(ActivityType.RUN, name = "Rahasia", feel = Feel.EASY, shoeId = "daily"))
    now = 8_000
    store.delete(id)

    assertEquals(0, db.recordings().pointCount(id))
    assertEquals(emptyList<Split>(), store.splits(id))
    val mark = db.recordings().withDeleted(id)!!
    assertEquals(8_000L, mark.deletedAtMs)
    assertEquals(8_000, mark.updatedAtMs)
    assertNull(mark.name)
    assertNull(mark.feel)
    assertNull(mark.shoeId)
    assertNull(mark.rhythm)
  }

  private suspend fun finishedRun(startedAtMs: Long): String {
    val id = store.begin(ActivityType.RUN, startedAtMs)
    store.finish(id, startedAtMs + 500, Checkpoint(10.0, 500, 0, 0))
    return id
  }

  private fun point(recordingId: String, segment: Int = 0) =
    PointEntity(
      recordingId = recordingId,
      segment = segment,
      movingMs = 1_000,
      wallMs = 1_000,
      lat = -6.2,
      lon = 106.8,
      altM = null,
      accuracyM = 4f,
      speedMps = null,
    )

  @Test
  fun theRhythmGoesOnWhenARecordingIsContinued() = runBlocking {
    val id = store.begin(ActivityType.WALK, startedAtMs = 5)
    store.save(id, emptyList(), Checkpoint(80.0, 61_000, 0, 0, steps = 113, rhythm = listOf(111, 2)))
    val run = store.unfinished()!!
    assertEquals(listOf(111, 2), run.checkpoint().rhythm)
  }

  @Test
  fun aShoeCanBePutOnWithoutChangingTheRest() = runBlocking {
    val id = store.begin(ActivityType.RUN, startedAtMs = 5)
    store.finish(id, 500_000, Checkpoint(1_000.0, 300_000, 0, 0))
    store.edit(id, Edits(ActivityType.RUN, "Lomba", Feel.HARD, hidesStart = false))
    store.wear(id, "fast")
    val run = store.recording(id).first()!!
    assertEquals(Edits(ActivityType.RUN, "Lomba", Feel.HARD, "fast", hidesStart = false), run.edits())
    store.delete(id)
  }
}
