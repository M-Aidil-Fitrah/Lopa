package com.lopa.app.record

import android.database.SQLException
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingDao
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.Split
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.route.RoutePoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecorderTest {

  @Test
  fun startingTwiceMakesOneRecording() = recorderTest {
    launch { recorder.start(ActivityType.RUN) }
    launch { recorder.start(ActivityType.WALK) }
    seconds(1)
    assertEquals(RunStatus.RECORDING, session.state.value.status)
    recorder.finish()
    assertEquals(ActivityType.RUN, store.finished().first().single().activity)
  }

  @Test
  fun progressIsSavedEveryFiveSeconds() = recorderTest {
    recorder.start(ActivityType.RUN)
    seconds(12)

    val saved = store.unfinished()!!
    assertEquals(10_000, saved.movingMs)
    assertEquals(saved.pointCount, dao.pointCount(saved.id))
    assertTrue("distance ${saved.distanceM}", saved.distanceM in 24.0..30.1)
  }

  @Test
  fun finishSavesEverythingAndGoesIdle() = recorderTest {
    recorder.start(ActivityType.RUN)
    seconds(12)
    recorder.finish()

    val run = store.finished().first().single()
    assertEquals(12_000, run.movingMs)
    assertEquals(WALL_START + 12_000, run.endedAtMs)
    assertEquals(run.pointCount, dao.pointCount(run.id))
    assertNull(store.unfinished())
    assertEquals(RunStatus.IDLE, session.state.value.status)
  }

  @Test
  fun finishAsksForANameOnce() = recorderTest {
    recorder.start(ActivityType.RUN)
    seconds(12)
    assertNull(session.justFinished.value)
    recorder.finish()
    assertEquals(store.finished().first().single().id, session.justFinished.value)

    session.reset()
    assertEquals(store.finished().first().single().id, session.justFinished.value)
    session.saveScreenOpened()
    assertNull(session.justFinished.value)
  }

  @Test
  fun pauseSavesAtOnceAndStopsCounting() = recorderTest {
    recorder.start(ActivityType.RUN)
    seconds(7)
    recorder.pause()
    val atPause = store.unfinished()!!
    seconds(60)

    assertEquals(7_000, atPause.movingMs)
    assertEquals(atPause.pointCount, dao.pointCount(atPause.id))
    assertEquals(RunStatus.PAUSED, session.state.value.status)
    assertEquals(7_000, session.state.value.movingMs)
  }

  @Test
  fun everyResumeStartsANewSegment() = recorderTest {
    recorder.start(ActivityType.RUN)
    seconds(5)
    val id = store.unfinished()!!.id
    recorder.pause()
    seconds(5)
    recorder.resume()
    seconds(6)
    assertEquals(1, store.lastSegment(id))
  }

  @Test
  fun theRouteOnScreenGrowsAndEndsWithTheRecording() = recorderTest {
    recorder.start(ActivityType.RUN)
    seconds(4)
    recorder.pause()
    val beforePause = session.route.value.size
    recorder.resume()
    seconds(4)

    val route = session.route.value
    assertTrue("points $beforePause", beforePause >= 3)
    assertTrue(route.size > beforePause)
    assertEquals(listOf(0, 1), route.map { it.segment }.distinct())
    assertEquals(route.last().lat, session.position.value!!.lat, 0.0)

    recorder.finish()
    assertTrue(session.route.value.isEmpty())
    assertNull(session.position.value)
  }

  @Test
  fun aContinuedRecordingShowsItsEarlierRoute() = recorderTest {
    val id = store.begin(ActivityType.RUN, startedAtMs = 1_000)
    store.save(id, listOf(savedPoint(id, segment = 0)), Checkpoint(3.0, 1_000, 1, 0))
    recorder.start(ActivityType.RUN, resumeId = id)
    assertEquals(listOf(RoutePoint(0, 0.0, 0.0)), session.route.value)

    seconds(3)
    assertEquals(listOf(0, 1), session.route.value.map { it.segment }.distinct())
  }

  @Test
  fun losingPermissionKeepsTheRecordingAlive() = recorderTest {
    gps = { if (now() < 60_000) flow { throw SecurityException("revoked") } else steadyRun() }
    recorder.start(ActivityType.RUN)
    seconds(59)
    assertEquals(RunStatus.RECORDING, session.state.value.status)
    assertEquals(0, session.state.value.pointCount)
    seconds(10)
    assertEquals(GpsSignal.GOOD, session.state.value.signal)
  }

  /** Two steps come every second, right on the second, and half a second later nothing is due. */
  @Test
  fun stepsAndDistanceShowAsSoonAsTheyAreKnown() = recorderTest {
    gps = {
      flow {
        delay(300)
        emit(point(northM = 0.0, second = 0))
        delay(1_000)
        emit(point(northM = 9.0, second = 1))
        awaitCancellation()
      }
    }
    recorder.start(ActivityType.RUN)
    seconds(1)
    assertEquals(2, session.state.value.steps)
    advance(300)
    assertEquals(9.0, session.state.value.distanceM, 0.1)
  }

  @Test
  fun lostSignalIsShownWhileRecordingGoesOn() = recorderTest {
    gps = { flow { emit(pointNow()) } }
    recorder.start(ActivityType.RUN)
    seconds(30)
    assertEquals(GpsSignal.LOST, session.state.value.signal)
    assertEquals(30_000, session.state.value.movingMs)
  }

  @Test
  fun interruptedRecordingContinuesAfterRestart() = recorderTest {
    val id = store.begin(ActivityType.WALK, startedAtMs = 1_000)
    store.save(id, listOf(savedPoint(id, segment = 3)), Checkpoint(4630.0, 1_500_000, 1, 900))

    assertTrue(recorder.start(ActivityType.RUN, resumeId = id))
    seconds(10)
    recorder.finish()

    val run = store.finished().first().single()
    assertEquals(id, run.id)
    assertEquals(ActivityType.WALK, run.activity)
    assertEquals(1_510_000, run.movingMs)
    assertTrue("distance ${run.distanceM}", run.distanceM in 4630.0..4665.0)
    assertEquals(4, store.lastSegment(id))
    assertEquals(run.pointCount, dao.pointCount(id))
  }

  @Test
  fun unknownRecordingIsNotContinued() = recorderTest {
    assertFalse(recorder.start(ActivityType.RUN, resumeId = "gone"))
    assertNull(store.unfinished())
    assertEquals(RunStatus.IDLE, session.state.value.status)
  }

  @Test
  fun failedSaveIsRetriedWithoutLosingPoints() = recorderTest {
    recorder.start(ActivityType.RUN)
    failSaves = true
    seconds(12)
    failSaves = false
    seconds(5)

    val saved = store.unfinished()!!
    assertEquals(15_000, saved.movingMs)
    assertEquals(saved.pointCount, dao.pointCount(saved.id))
  }

  @Test
  fun standingStillPausesAndSavesTheCutTime() = recorderTest {
    gps = { runThenStand(runSeconds = 10) }
    recorder.start(ActivityType.RUN)
    seconds(17)

    assertEquals(RunStatus.AUTO_PAUSED, session.state.value.status)
    val saved = store.unfinished()!!
    assertEquals(10_000, saved.movingMs)
    assertEquals(10_000, dao.lastPointMs(saved.id))
  }

  @Test
  fun autoPauseCanBeTurnedOff() = recorderTest {
    autoPause = false
    gps = { runThenStand(runSeconds = 10) }
    recorder.start(ActivityType.RUN)
    seconds(30)
    assertEquals(RunStatus.RECORDING, session.state.value.status)
    assertEquals(30_000, session.state.value.movingMs)
  }

  @Test
  fun autoPauseCanBeOverruled() = recorderTest {
    gps = { runThenStand(runSeconds = 10) }
    recorder.start(ActivityType.RUN)
    seconds(20)
    recorder.resume()
    assertEquals(RunStatus.RECORDING, session.state.value.status)
    assertEquals(0, store.lastSegment(store.unfinished()!!.id))
  }

  @Test
  fun stepsAndSplitsSurviveARestart() = recorderTest {
    recorder.start(ActivityType.RUN)
    seconds(700)
    recorder.finish()

    val run = store.finished().first().single()
    assertEquals(1_400, run.steps)
    assertEquals(listOf(1, 2), store.splits(run.id).map { it.km })
  }

  @Test
  fun continuedRecordingKeepsItsSplits() = recorderTest {
    val id = store.begin(ActivityType.RUN, startedAtMs = 1_000)
    val before = listOf(Split(1, 340_000))
    store.save(id, emptyList(), Checkpoint(1_400.0, 480_000, 0, 0, steps = 900, splits = before))

    recorder.start(ActivityType.RUN, resumeId = id)
    seconds(1)
    assertEquals(before, session.state.value.splits)
    assertEquals(902, session.state.value.steps)
  }

  @Test
  fun commandsWithoutARecordingDoNothing() = recorderTest {
    recorder.pause()
    recorder.resume()
    recorder.finish()
    assertEquals(RunState(), session.state.value)
  }

  private fun recorderTest(body: suspend Setup.() -> Unit) = runTest {
    val setup = Setup(this)
    try {
      setup.body()
    } finally {
      setup.close()
    }
  }

  private class Setup(private val test: TestScope) {
    private val db = inMemoryDatabase(StandardTestDispatcher(test.testScheduler))
    var failSaves = false
    val dao: RecordingDao =
      object : RecordingDao by db.recordings() {
        override suspend fun save(
          id: String,
          points: List<PointEntity>,
          totals: Checkpoint,
          now: Long,
        ) {
          if (failSaves) throw SQLException("disk full")
          db.recordings().save(id, points, totals, now)
        }
      }
    val store = RecordingStore(dao, now = { WALL_START + now() })
    val session = RecordingSession()
    var gps: () -> Flow<GpsPoint> = ::steadyRun
    var autoPause = true
    val recorder =
      Recorder(
        store = store,
        session = session,
        points = flow { emitAll(gps()) },
        elapsedMs = ::now,
        wallMs = { WALL_START + now() },
        scope = test.backgroundScope,
        steps = twoStepsASecond(),
        autoPause = { autoPause },
      )

    fun now(): Long = test.testScheduler.currentTime

    fun launch(block: suspend () -> Unit) = test.launch { block() }

    fun seconds(count: Int) = advance(count * 1000L)

    fun advance(ms: Long) {
      test.advanceTimeBy(ms)
      test.runCurrent()
    }

    fun pointNow() = point(northM = now() / 1000 * 3.0, second = (now() / 1000).toInt())

    fun steadyRun(): Flow<GpsPoint> = flow {
      while (true) {
        emit(pointNow())
        delay(1_000)
      }
    }

    /** Steps stop together with the runner. */
    fun runThenStand(runSeconds: Int): Flow<GpsPoint> = flow {
      while (true) {
        val moving = now() <= runSeconds * 1000L
        if (!moving) standing = true
        val northM = minOf(now() / 1000, runSeconds.toLong()) * 3.0
        emit(point(northM, (now() / 1000).toInt(), speed = if (moving) 3f else 0f))
        delay(1_000)
      }
    }

    private var standing = false

    private fun twoStepsASecond(): Flow<Long> = flow {
      while (true) {
        delay(1_000)
        if (!standing) repeat(2) { emit(now()) }
      }
    }

    fun savedPoint(id: String, segment: Int) =
      PointEntity(
        recordingId = id,
        segment = segment,
        movingMs = 0,
        wallMs = 0,
        lat = 0.0,
        lon = 0.0,
        altM = null,
        accuracyM = 4f,
        speedMps = null,
      )

    fun close() = db.close()
  }

  private companion object {
    const val WALL_START = 1_700_000_000_000
  }
}
