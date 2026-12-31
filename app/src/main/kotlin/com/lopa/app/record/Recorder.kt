package com.lopa.app.record

import android.database.SQLException
import android.util.Log
import com.lopa.app.data.ActivityType
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.checkpoint
import com.lopa.app.training.Workout
import com.lopa.app.training.toJson
import com.lopa.app.training.workoutOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs one recording at a time: feeds GPS points and steps to the tracker, shows progress at once
 * and saves it every five seconds. [scope] must run on a single thread.
 */
class Recorder(
  private val store: RecordingStore,
  private val session: RecordingSession,
  private val points: Flow<GpsPoint>,
  private val elapsedMs: () -> Long,
  private val wallMs: () -> Long,
  private val scope: CoroutineScope,
  private val steps: Flow<Long> = emptyFlow(),
  private val motion: Flow<Motion> = emptyFlow(),
  private val autoPause: () -> Boolean = { true },
) {
  private class Active(val id: String, val tracker: RunTracker, var segment: Int) {
    val unsaved = mutableListOf<PointEntity>()
    var job: Job? = null
  }

  private val lock = Mutex()
  private var active: Active? = null

  /** Starts a recording, or continues [resumeId]. Returns false if there was nothing to start. */
  suspend fun start(
    activity: ActivityType,
    resumeId: String? = null,
    workout: Workout? = null,
  ): Boolean =
    lock.withLock {
      if (active != null) return false
      val run =
        if (resumeId == null) {
          val id = store.begin(activity, wallMs(), workout?.toJson())
          Active(id, RunTracker(activity, workout = workout), segment = 0)
        } else {
          continued(resumeId) ?: return false
        }
      active = run
      session.showRoute(store.route(run.id))
      run.tracker.start(elapsedMs())
      publish(run)
      run.job =
        scope.launch {
          launch { collectPoints(run) }
          launch {
            steps.collect {
              run.tracker.onStep(it)
              publish(run)
            }
          }
          launch { motion.collect(run.tracker::onMotion) }
          keepTime(run)
        }
      true
    }

  suspend fun pause() {
    lock.withLock {
      val run = active ?: return
      run.tracker.pause(elapsedMs())
      publish(run)
      trySave(run)
    }
  }

  suspend fun resume() {
    lock.withLock {
      val run = active ?: return
      if (run.tracker.status == RunStatus.RECORDING) return
      if (run.tracker.status == RunStatus.PAUSED) run.segment++
      run.tracker.resume(elapsedMs())
      publish(run)
    }
  }

  /** Ends the lap, and saves it at once. */
  suspend fun markLap() {
    lock.withLock {
      val run = active ?: return
      run.tracker.markLap(elapsedMs())
      publish(run)
      trySave(run)
    }
  }

  suspend fun finish() {
    lock.withLock {
      val run = active ?: return
      run.tracker.pause(elapsedMs())
      save(run)
      store.finish(run.id, wallMs(), run.tracker.checkpoint(elapsedMs()))
      run.job?.cancel()
      active = null
      session.finished(run.id)
      session.reset()
    }
  }

  private suspend fun continued(id: String): Active? {
    val recording = store.unfinished()?.takeIf { it.id == id } ?: return null
    val checkpoint = recording.checkpoint(store.splits(id), store.laps(id))
    val segment = (store.lastSegment(id) ?: -1) + 1
    val tracker = RunTracker(recording.activity, checkpoint, workoutOf(recording.workout))
    return Active(id, tracker, segment)
  }

  private suspend fun collectPoints(run: Active) {
    points
      .retryWhen { cause, _ ->
        delay(GPS_RETRY_MS)
        cause is SecurityException
      }
      .collect { p ->
        val belongs = run.tracker.onPoint(p)
        if (belongs) run.unsaved += p.toEntity(run)
        session.moveTo(p, addToSegment = if (belongs) run.segment else null)
        publish(run)
      }
  }

  private suspend fun keepTime(run: Active) {
    var seconds = 0
    while (true) {
      delay(1_000)
      val stopped = autoPause() && run.tracker.pauseIfStill(elapsedMs())
      publish(run)
      if (++seconds % SAVE_EVERY_SECONDS == 0 || stopped) {
        lock.withLock { trySave(run, cutTimes = stopped) }
      }
    }
  }

  /** A failed save, such as a full disk, keeps the points in memory for the next try. */
  private suspend fun trySave(run: Active, cutTimes: Boolean = false) {
    try {
      save(run)
      if (cutTimes) store.cutPointTimes(run.id, run.tracker.movingAt(elapsedMs()))
    } catch (e: SQLException) {
      Log.w("Recorder", "Could not save the recording yet", e)
    }
  }

  private suspend fun save(run: Active) {
    val batch = run.unsaved.toList()
    store.save(run.id, batch, run.tracker.checkpoint(elapsedMs()))
    run.unsaved.subList(0, batch.size).clear()
  }

  private fun publish(run: Active) = session.publish(run.tracker.state(elapsedMs()))

  private fun GpsPoint.toEntity(run: Active) =
    PointEntity(
      recordingId = run.id,
      segment = run.segment,
      movingMs = run.tracker.movingAt(elapsedMs),
      wallMs = wallMs,
      lat = lat,
      lon = lon,
      altM = altM,
      accuracyM = accuracyM,
      speedMps = speedMps,
    )

  private companion object {
    const val SAVE_EVERY_SECONDS = 5
    const val GPS_RETRY_MS = 5_000L
  }
}
