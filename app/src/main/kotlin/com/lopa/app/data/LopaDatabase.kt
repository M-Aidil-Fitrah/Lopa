package com.lopa.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Database(entities = [RecordingEntity::class, PointEntity::class], version = 1)
abstract class LopaDatabase : RoomDatabase() {
  abstract fun recordings(): RecordingDao
}

@Dao
interface RecordingDao {
  @Insert suspend fun insert(recording: RecordingEntity)

  @Insert suspend fun insertPoints(points: List<PointEntity>)

  @Query(
    """
    UPDATE recording
    SET distanceM = :distanceM, movingMs = :movingMs, pointCount = :pointCount,
      longestGapMs = :longestGapMs, updatedAtMs = :now
    WHERE id = :id
    """
  )
  suspend fun updateTotals(
    id: String,
    distanceM: Double,
    movingMs: Long,
    pointCount: Int,
    longestGapMs: Long,
    now: Long,
  )

  @Query("UPDATE recording SET endedAtMs = :endedAtMs WHERE id = :id")
  suspend fun markEnded(id: String, endedAtMs: Long)

  @Transaction
  suspend fun save(id: String, points: List<PointEntity>, totals: Checkpoint, now: Long) {
    insertPoints(points)
    updateTotals(id, totals.distanceM, totals.movingMs, totals.pointCount, totals.longestGapMs, now)
  }

  @Transaction
  suspend fun finish(id: String, endedAtMs: Long, totals: Checkpoint, now: Long) {
    save(id, emptyList(), totals, now)
    markEnded(id, endedAtMs)
  }

  @Query("DELETE FROM recording WHERE id = :id AND endedAtMs IS NULL")
  suspend fun deleteUnfinished(id: String)

  @Query("SELECT * FROM recording WHERE endedAtMs IS NULL ORDER BY startedAtMs DESC LIMIT 1")
  suspend fun unfinished(): RecordingEntity?

  @Query("SELECT MAX(segment) FROM point WHERE recordingId = :id")
  suspend fun lastSegment(id: String): Int?

  @Query("SELECT COUNT(*) FROM point WHERE recordingId = :id")
  suspend fun pointCount(id: String): Int

  @Query(
    "SELECT * FROM recording WHERE endedAtMs IS NOT NULL AND deletedAtMs IS NULL ORDER BY startedAtMs DESC"
  )
  fun finished(): Flow<List<RecordingEntity>>
}
