package com.lopa.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** A best effort of a run, with the moment that run began. */
data class Effort(
  val recordingId: String,
  val distance: RaceDistance,
  val movingMs: Long,
  val startedAtMs: Long,
)

@Dao
interface EffortDao {
  /** Oldest run first. Walks have efforts too, for when they turn out to be runs. */
  @Query(
    """
    SELECT effort.recordingId, effort.distance, effort.movingMs, recording.startedAtMs
    FROM effort JOIN recording ON recording.id = effort.recordingId
    WHERE recording.activity = 'RUN' AND recording.deletedAtMs IS NULL
    ORDER BY recording.startedAtMs, recording.id
    """
  )
  fun ofRuns(): Flow<List<Effort>>

  /** Finished recordings whose efforts were never found, or by an older calculation. */
  @Query(
    """
    SELECT id FROM recording
    WHERE endedAtMs IS NOT NULL AND deletedAtMs IS NULL AND effortsVersion < :version
    ORDER BY startedAtMs DESC
    """
  )
  fun waiting(version: Int): Flow<List<String>>

  /** Does nothing when the recording was changed after its points were read. */
  @Transaction
  suspend fun replace(
    recording: RecordingEntity,
    efforts: Map<RaceDistance, Long>,
    version: Int,
  ) {
    if (markFound(recording.id, recording.updatedAtMs, version) == 0) return
    clear(recording.id)
    insert(efforts.map { (distance, movingMs) -> EffortEntity(recording.id, distance, movingMs) })
  }

  @Query(
    "UPDATE recording SET effortsVersion = :version WHERE id = :id AND updatedAtMs = :updatedAtMs AND deletedAtMs IS NULL"
  )
  suspend fun markFound(id: String, updatedAtMs: Long, version: Int): Int

  @Query("DELETE FROM effort WHERE recordingId = :id") suspend fun clear(id: String)

  @Insert suspend fun insert(efforts: List<EffortEntity>)
}
