package com.lopa.app.data

import com.lopa.app.route.Replay
import com.lopa.app.route.RoutePoint
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Everything the app keeps on the phone. Every change stamps updatedAtMs, which tells sync what to
 * send. [onChange] is called when a finished recording is new, changed or deleted.
 */
class RecordingStore(
  private val dao: RecordingDao,
  private val now: () -> Long = System::currentTimeMillis,
  private val onChange: () -> Unit = {},
) {
  /** [workout] is JSON, or null for a plain run or walk. */
  suspend fun begin(activity: ActivityType, startedAtMs: Long, workout: String? = null): String {
    val id = UUID.randomUUID().toString()
    dao.insert(
      RecordingEntity(
        id = id,
        activity = activity,
        startedAtMs = startedAtMs,
        updatedAtMs = now(),
        workout = workout,
      )
    )
    return id
  }

  suspend fun save(id: String, points: List<PointEntity>, checkpoint: Checkpoint) =
    dao.save(id, points, checkpoint, now())

  /** Call after auto-pause, when the waiting time has been cut from the recording. */
  suspend fun cutPointTimes(id: String, movingMs: Long) = dao.cutPointTimes(id, movingMs)

  suspend fun finish(id: String, endedAtMs: Long, checkpoint: Checkpoint) {
    dao.finish(id, endedAtMs, checkpoint, now())
    onChange()
  }

  /** Deletes a recording for good, but only while it is unfinished. */
  suspend fun discard(id: String) = dao.deleteUnfinished(id)

  suspend fun unfinished(): RecordingEntity? = dao.unfinished()

  suspend fun lastSegment(id: String): Int? = dao.lastSegment(id)

  suspend fun splits(id: String): List<Split> = dao.splits(id).map { Split(it.km, it.movingMs, it.steps) }

  suspend fun laps(id: String): List<Lap> =
    dao.laps(id).map { Lap(it.kind, it.distanceM, it.movingMs) }

  /** Null when there is no route to run again. */
  suspend fun replay(recording: RecordingEntity): Replay? =
    withContext(Dispatchers.Default) {
      Replay(dao.points(recording.id), recording.distanceM, recording.movingMs)
    }

  suspend fun points(id: String): List<PointEntity> = dao.points(id)

  /** The way as recorded, oldest spot first. */
  suspend fun route(id: String): List<RoutePoint> = dao.route(id)

  fun finished(): Flow<List<RecordingEntity>> = dao.finished()

  /** One finished recording, or null once it is deleted. */
  fun recording(id: String): Flow<RecordingEntity?> = dao.recording(id)

  suspend fun edit(id: String, edits: Edits) {
    dao.edit(id, edits.activity, edits.name, edits.feel, edits.shoeId, edits.hidesStart, now())
    onChange()
  }

  suspend fun wear(id: String, shoeId: String?) {
    dao.wear(id, shoeId, now())
    onChange()
  }

  /** Deletes a finished recording. Its route and splits are gone for good. */
  suspend fun delete(id: String) {
    dao.delete(id, now())
    onChange()
  }
}
