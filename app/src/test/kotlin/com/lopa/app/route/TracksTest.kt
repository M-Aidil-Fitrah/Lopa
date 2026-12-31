package com.lopa.app.route

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TracksTest {

  private val phone = inMemoryDatabase()
  private val store = RecordingStore(phone.recordings())
  private val tracks = Tracks(phone.tracks(), phone.recordings())

  @After fun close() = phone.close()

  @Test
  fun aFinishedRecordingGetsATrack() = keepingUp {
    val id = finished((0..200).map { at(0, it * 3, 0) })
    val track = waitFor { it.size == 1 }.single()
    assertEquals(id, track.recordingId)
    assertEquals(600.0, track.distanceM, .1)
    assertEquals(2, track.route.size)
    assertEquals(600.0, track.route.lengthM(), 2.0)
  }

  @Test
  fun aDeletedRecordingLeavesNoTrack() = keepingUp {
    val id = finished((0..200).map { at(0, it * 3, 0) })
    waitFor { it.size == 1 }
    store.delete(id)
    waitFor { it.isEmpty() }
    assertEquals(0, phone.tracks().count())
  }

  @Test
  fun aRecordingWithoutGpsIsLookedAtOnce() = keepingUp {
    finished(emptyList())
    withTimeout(5_000) { phone.tracks().waiting(TRACK_VERSION).first { it.isEmpty() } }
    assertEquals(1, phone.tracks().count())
    assertEquals(emptyList<Track>(), tracks.all.first())
  }

  @Test
  fun theHeatIsDrawnAnewOnlyForOtherRecordings() = keepingUp {
    finished((0..200).map { at(0, it * 3, 0) })
    val one = waitFor { it.size == 1 }
    val heat = tracks.heat(one, null)
    assertSame(heat, tracks.heat(waitFor { true }, null))
    assertEquals(0, tracks.heat(one, ActivityType.WALK).size)
    finished((0..200).map { at(0, it * 3, 500) })
    assertEquals(2, tracks.heat(waitFor { it.size == 2 }, null).size)
  }

  private suspend fun waitFor(done: (List<Track>) -> Boolean) =
    withTimeout(5_000) { tracks.all.first(done) }

  private suspend fun finished(route: List<RoutePoint>): String {
    val id = store.begin(ActivityType.RUN, 1)
    val points =
      route.mapIndexed { i, it ->
        PointEntity(0, id, it.segment, i * 1000L, i * 1000L, it.lat, it.lon, null, 4f, null)
      }
    val totals = Checkpoint(600.0, 200_000, points.size, 1_000)
    store.save(id, points, totals)
    store.finish(id, 200_000, totals)
    return id
  }

  private fun keepingUp(test: suspend () -> Unit) = runBlocking {
    val keeping = launch { tracks.keepUp() }
    test()
    keeping.cancel()
  }
}
