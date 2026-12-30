package com.lopa.app.data

import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** Everything the app keeps on the phone. Every change stamps updatedAtMs, which later drives sync. */
class RecordingStore(
  private val dao: RecordingDao,
  private val now: () -> Long = System::currentTimeMillis,
) {
  suspend fun begin(activity: ActivityType, startedAtMs: Long): String {
    val id = UUID.randomUUID().toString()
    dao.insert(
      RecordingEntity(id = id, activity = activity, startedAtMs = startedAtMs, updatedAtMs = now())
    )
    return id
  }

  suspend fun save(id: String, points: List<PointEntity>, checkpoint: Checkpoint) =
    dao.save(id, points, checkpoint, now())

  /** Call after auto-pause, when the waiting time has been cut from the recording. */
  suspend fun cutPointTimes(id: String, movingMs: Long) = dao.cutPointTimes(id, movingMs)

  suspend fun finish(id: String, endedAtMs: Long, checkpoint: Checkpoint) =
    dao.finish(id, endedAtMs, checkpoint, now())

  /** Deletes a recording for good, but only while it is unfinished. */
  suspend fun discard(id: String) = dao.deleteUnfinished(id)

  suspend fun unfinished(): RecordingEntity? = dao.unfinished()

  suspend fun lastSegment(id: String): Int? = dao.lastSegment(id)

  suspend fun splits(id: String): List<Split> = dao.splits(id).map { Split(it.km, it.movingMs) }

  fun finished(): Flow<List<RecordingEntity>> = dao.finished()
}
