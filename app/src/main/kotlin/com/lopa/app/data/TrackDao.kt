package com.lopa.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * The way of a recording as a short text, to draw many of them at once. It is found again from the
 * points when [version] is old, and stays on the phone.
 */
@Entity(
  tableName = "track",
  foreignKeys =
    [
      ForeignKey(
        entity = RecordingEntity::class,
        parentColumns = ["id"],
        childColumns = ["recordingId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
)
data class TrackEntity(@PrimaryKey val recordingId: String, val version: Int, val line: String)

/** A track with what is known about its recording. */
data class TrackRow(
  val recordingId: String,
  val activity: ActivityType,
  val startedAtMs: Long,
  val distanceM: Double,
  val movingMs: Long,
  val name: String?,
  val line: String,
)

@Dao
interface TrackDao {
  /** Newest first, without the recordings that have no route. */
  @Query(
    """
    SELECT track.recordingId, recording.activity, recording.startedAtMs, recording.distanceM,
      recording.movingMs, recording.name, track.line
    FROM track JOIN recording ON recording.id = track.recordingId
    WHERE recording.deletedAtMs IS NULL AND track.line != ''
    ORDER BY recording.startedAtMs DESC, recording.id
    """
  )
  fun all(): Flow<List<TrackRow>>

  /** Finished recordings without a track, or with one from an older calculation. */
  @Query(
    """
    SELECT recording.id FROM recording LEFT JOIN track ON track.recordingId = recording.id
    WHERE recording.endedAtMs IS NOT NULL AND recording.deletedAtMs IS NULL
      AND (track.version IS NULL OR track.version < :version)
    ORDER BY recording.startedAtMs DESC
    """
  )
  fun waiting(version: Int): Flow<List<String>>

  @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(track: TrackEntity)

  @Query("SELECT COUNT(*) FROM track") suspend fun count(): Int
}
